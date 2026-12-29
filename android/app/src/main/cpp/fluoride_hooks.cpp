/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

#include <android/log.h>
#include <cstring>
#include <string>
#include <vector>
#include <fcntl.h>
#include <unistd.h>
#include <sys/stat.h>
#include <elf.h>
#include <atomic>
#include <array>
#include <chrono>
#include <mutex>
#include <jni.h>
#include "helpers.h"

#include "fluoride_hooks.h"

static std::atomic<bool> enableSdpHook(false);

static HookFunType hook_func = nullptr;

static uint8_t (*original_l2c_fcr_chk_chan_modes)(void *) = nullptr;

uint8_t fake_l2c_fcr_chk_chan_modes(void *p_ccb) {
    LOGI("fake_l2c_fcr_chk_chan_modes called");
    uint8_t orig = 0;
    if (original_l2c_fcr_chk_chan_modes)
        orig = original_l2c_fcr_chk_chan_modes(p_ccb);

    LOGI("fake_l2c_fcr_chk_chan_modes: orig = %d, returning 1", orig);
    return 1;
}

static tBTA_STATUS (*original_BTA_DmSetLocalDiRecord)(tSDP_DI_RECORD *, uint32_t *) = nullptr;

tBTA_STATUS fake_BTA_DmSetLocalDiRecord(tSDP_DI_RECORD *p_device_info, uint32_t *p_handle) {

    LOGI("fake_BTA_DmSetLocalDiRecord called");

    if (original_BTA_DmSetLocalDiRecord &&
        enableSdpHook.load(std::memory_order_relaxed))
        original_BTA_DmSetLocalDiRecord(p_device_info, p_handle);

    LOGI("fake_BTA_DmSetLocalDiRecord: modifying vendor to 0x004C, vendor_id_source to 0x0001");

    if (p_device_info) {
        p_device_info->vendor = 0x004C;
        p_device_info->vendor_id_source = 0x0001;
    }

    LOGI("fake_BTA_DmSetLocalDiRecord: returning status %d",
         original_BTA_DmSetLocalDiRecord ? original_BTA_DmSetLocalDiRecord(p_device_info, p_handle)
                                         : BTA_FAILURE);
    return original_BTA_DmSetLocalDiRecord ? original_BTA_DmSetLocalDiRecord(p_device_info,
                                                                             p_handle)
                                           : BTA_FAILURE;
}


// ColorOS drops a play key that is the first key after the remote control channel connects
// (oplus_handle_passthrough_cmd), so the first squeeze after a pause made on the phone did nothing. It skips that rule
// for devices on its "OplusDisableDropAutoPlay" exception list. The AirPods are answered as listed here, in memory:
// adding them to ColorOS's own list would save them on the phone, where they'd outlive LibrePods.
static constexpr const char *kDropAutoPlayException = "OplusDisableDropAutoPlay";
// interop_oplus_match_addr_name(char const*, RawAddress const*). The _fwk variant's name contains this one.
static constexpr const char *kMatchAddrNameSymbol = "_Z29interop_oplus_match_addr_namePKcPK10RawAddress";
static constexpr int64_t kSkipLogIntervalSeconds = 10;

// RawAddress is its six bytes, first written one first
using BluetoothAddress = std::array<uint8_t, 6>;
static_assert(sizeof(BluetoothAddress) == 6);

static bool (*original_match_addr_name)(const char *, const uint8_t *) = nullptr;
// What became of the hook (see firstKeyHookState): Kotlin lists the AirPods only once it's in
static constexpr int kFirstKeyPending = 0, kFirstKeyHooked = 1, kFirstKeyUnavailable = -1;
static std::atomic<int> firstKeyState(kFirstKeyPending);
static std::mutex firstKeyMutex;
static std::vector<BluetoothAddress> firstKeyExempt; // the paired AirPods, guarded by firstKeyMutex

static bool isFirstKeyExempt(const uint8_t *address) {
    std::lock_guard<std::mutex> lock(firstKeyMutex);
    for (const auto &exempt : firstKeyExempt) {
        if (!memcmp(exempt.data(), address, exempt.size())) return true;
    }
    return false;
}

// ColorOS asks for every key the AirPods send, so this only says it now and then
static void logFirstKeySkip() {
    static std::atomic<int64_t> lastLoggedAt(0);
    const int64_t now = std::chrono::duration_cast<std::chrono::seconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
    const int64_t last = lastLoggedAt.load(std::memory_order_relaxed);
    if (last != 0 && now - last < kSkipLogIntervalSeconds) return;
    lastLoggedAt.store(now, std::memory_order_relaxed);
    LOGI("first-key rule skipped for AirPods");
}

static bool fake_match_addr_name(const char *feature, const uint8_t *address) {
    // All of ColorOS's device exceptions come through here: anything but this one goes straight on
    if (feature && address && !strcmp(feature, kDropAutoPlayException) && isFirstKeyExempt(address)) {
        logFirstKeySkip();
        return true;
    }
    return original_match_addr_name && original_match_addr_name(feature, address);
}

static void hookFirstKeyRule(uintptr_t base, uint64_t offset) {
    if (!offset) {
        LOGI("first-key rule: symbol not found, left as it is");
        firstKeyState.store(kFirstKeyUnavailable);
        return;
    }
    if (hook_func(reinterpret_cast<void *>(base + offset), (void *) fake_match_addr_name,
                  (void **) &original_match_addr_name) != 0) {
        LOGE("first-key rule: hook failed, left as it is");
        firstKeyState.store(kFirstKeyUnavailable);
        return;
    }
    firstKeyState.store(kFirstKeyHooked);
    LOGI("first-key rule: hook installed");
}

static bool hookLibrary(const char *libname) {
    LOGI("hookLibrary called with libname: %s", libname);

    if (!hook_func) {
        LOGE("hook_func not initialized");
        return false;
    }

    std::string path;
    if (!getLibraryPath(libname, path)) {
        LOGE("Failed to locate %s", libname);
        return false;
    }
    LOGI("hookLibrary: located path: %s", path.c_str());

    int fd = open(path.c_str(), O_RDONLY);
    if (fd < 0) {
        LOGE("hookLibrary: open failed");
        return false;
    }

    struct stat st{};
    if (fstat(fd, &st) != 0) {
        LOGE("hookLibrary: fstat failed");
        close(fd);
        return false;
    }
    LOGI("hookLibrary: opened file, size: %lld", (long long) st.st_size);

    std::vector<uint8_t> file(st.st_size);
    read(fd, file.data(), st.st_size);
    close(fd);

    auto *eh = reinterpret_cast<Elf64_Ehdr *>(file.data());
    auto *shdr = reinterpret_cast<Elf64_Shdr *>(
            file.data() + eh->e_shoff);

    const char *shstr = reinterpret_cast<const char *>(
            file.data() + shdr[eh->e_shstrndx].sh_offset);

    uint64_t chk_offset = 0;
    uint64_t sdp_offset = 0;
    uint64_t first_key_offset = 0;
    const bool isStackLibrary = !strcmp(libname, "libbluetooth_jni.so");

    for (int i = 0; i < eh->e_shnum; ++i) {
        if (!strcmp(shstr + shdr[i].sh_name, ".gnu_debugdata")) {
            LOGI("hookLibrary: found .gnu_debugdata section");

            std::vector<uint8_t> compressed(file.begin() + shdr[i].sh_offset,
                                            file.begin() + shdr[i].sh_offset + shdr[i].sh_size);

            std::vector<uint8_t> decompressed;

            if (decompressXZ(compressed.data(), compressed.size(), decompressed)) {
                chk_offset = findSymbolOffset(decompressed, "l2c_fcr_chk_chan_modes");
                sdp_offset = findSymbolOffset(decompressed, "BTA_DmSetLocalDiRecord");
                if (isStackLibrary) {
                    first_key_offset = findExactSymbolOffset(decompressed, kMatchAddrNameSymbol);
                }
            } else {
                LOGE("debugdata decompress failed");
            }

            break;
        }
    }

    if (!chk_offset) {
        LOGI("fallback dynsym chk");
        chk_offset = findSymbolOffsetDynsym(file, "l2c_fcr_chk_chan_modes");
    }

    if (!sdp_offset) {
        LOGI("fallback dynsym sdp");
        sdp_offset = findSymbolOffsetDynsym(file, "BTA_DmSetLocalDiRecord");
    }

    uintptr_t base = getModuleBase(libname);

    if (!base) {
        LOGE("hookLibrary: getModuleBase failed");
        return false;
    }

    if (chk_offset) {
        void *target = reinterpret_cast<void *>(base + chk_offset);
        hook_func(target, (void *) fake_l2c_fcr_chk_chan_modes,
                  (void **) &original_l2c_fcr_chk_chan_modes);
        LOGI("hooked chk");
    }

    if (sdp_offset) {
        void *target = reinterpret_cast<void *>(base + sdp_offset);
        hook_func(target, (void *) fake_BTA_DmSetLocalDiRecord,
                  (void **) &original_BTA_DmSetLocalDiRecord);
        LOGI("hooked sdp");
    }

    // Last, so that nothing about it can keep the hooks above from being installed
    if (isStackLibrary) hookFirstKeyRule(base, first_key_offset);

    return chk_offset || sdp_offset;
}

static void on_library_loaded(const char *name, void *) {
    LOGI("on_library_loaded called with name: %s", name);

    if (strstr(name, "libbluetooth_jni.so")) {
        LOGI("Bluetooth JNI loaded");
        hookLibrary("libbluetooth_jni.so");
    }

    if (strstr(name, "libbluetooth_qti.so")) {
        LOGI("Bluetooth QTI loaded");
        hookLibrary("libbluetooth_qti.so");
    }
}

extern "C" [[gnu::visibility("default")]]
[[gnu::used]]
NativeOnModuleLoaded native_init(const NativeAPIEntries *entries) {
    LOGI("native_init called with entries: %p", entries);
    hook_func = (HookFunType) entries->hook_func;
    LOGI("LibrePodsNativeHook initialized, sdp hook enabled: %d",
         enableSdpHook.load(std::memory_order_relaxed));
    return on_library_loaded;
}

extern "C" JNIEXPORT void JNICALL
Java_me_kavishdevar_librepods_utils_NativeBridge_setSdpHook(JNIEnv *, jobject thiz,
                                                            jboolean enable) {
    LOGI("setSdpHook called with enable: %d", enable);
    enableSdpHook.store(enable, std::memory_order_relaxed);

    LOGI("sdp hook enabled: %d", enable);
}

// The paired AirPods, six bytes each (see packBluetoothAddresses)
extern "C" JNIEXPORT void JNICALL
Java_me_kavishdevar_librepods_utils_NativeBridge_setFirstKeyExempt(JNIEnv *env, jobject,
                                                                   jbyteArray addresses) {
    std::vector<BluetoothAddress> list;
    if (addresses) {
        list.resize(env->GetArrayLength(addresses) / 6);
        if (!list.empty()) {
            env->GetByteArrayRegion(addresses, 0, static_cast<jsize>(list.size() * 6),
                                    reinterpret_cast<jbyte *>(list.data()));
        }
    }
    const size_t count = list.size();
    bool changed;
    {
        std::lock_guard<std::mutex> lock(firstKeyMutex);
        changed = list != firstKeyExempt;
        firstKeyExempt = std::move(list);
    }
    if (changed && firstKeyState.load() == kFirstKeyHooked) LOGI("first-key rule: %zu AirPods exempt", count);
}

extern "C" JNIEXPORT jint JNICALL
Java_me_kavishdevar_librepods_utils_NativeBridge_firstKeyHookState(JNIEnv *, jobject) {
    return firstKeyState.load();
}
