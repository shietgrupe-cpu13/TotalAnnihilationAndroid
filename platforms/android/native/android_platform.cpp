// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// Android's Storage Access Framework, adapted to GameFilesHooks. Persisted tree URIs are listed
// through the document provider; the engine keeps ownership of planning, validation and copying.
#include <SDL3/SDL.h>
#include <SDL3/SDL_system.h>

#include <jni.h>
#include <sys/stat.h>

#include <mutex>
#include <string>
#include <vector>

#include "oa/app/extension.hpp"
#include "oa/app/game_files_hooks.hpp"
#include "oa/app/platform_hooks.hpp"

namespace {
using namespace oa::app;

struct PickerState {
    std::mutex mutex;
    PickerDone done{};
    void* userdata{};
};

PickerState picker;

struct LocalRef {
    JNIEnv* environment{};
    jobject value{};

    LocalRef(JNIEnv* e, jobject object) : environment(e), value(object) {}

    ~LocalRef() {
        if (value != nullptr)
            environment->DeleteLocalRef(value);
    }

    [[nodiscard]] jobject get() const noexcept { return value; }
};

/// Returns SDL's JNI environment for this thread.
JNIEnv* env() noexcept {
    return static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
}

/// Returns SDL's current Activity as a local JNI reference.
jobject activity() noexcept {
    return static_cast<jobject>(SDL_GetAndroidActivity());
}

/// Copies one Java string into UTF-8.
std::string from_java(JNIEnv* e, jstring value) {
    if (value == nullptr)
        return {};
    const char* chars = e->GetStringUTFChars(value, nullptr);
    if (chars == nullptr)
        return {};
    std::string result(chars);
    e->ReleaseStringUTFChars(value, chars);
    return result;
}

/// Looks up an instance method and releases the temporary class reference.
jmethodID method(JNIEnv* e, jobject instance, const char* name, const char* signature) {
    LocalRef type(e, e->GetObjectClass(instance));
    return e->GetMethodID(static_cast<jclass>(type.get()), name, signature);
}

/// Offers the folder picker and provider-backed source access.
uint32_t capabilities(void*) noexcept {
    return static_cast<uint32_t>(GameFilesCapability::pick_folder) |
           static_cast<uint32_t>(GameFilesCapability::provider_files);
}

/// Writes the app-private destination for imported game data.
///
/// @param folder receives the absolute destination path
/// @return true when Android supplied a path
bool game_folder(void*, std::string* folder) noexcept {
    if (folder == nullptr)
        return false;
    JNIEnv* e = env();
    LocalRef app_ref(e, activity());
    jobject app = app_ref.get();
    if (e == nullptr || app == nullptr)
        return false;
    jstring path = static_cast<jstring>(
        e->CallObjectMethod(app, method(e, app, "oaGameFolderPath", "()Ljava/lang/String;"))
    );
    if (e->ExceptionCheck()) {
        e->ExceptionClear();
        return false;
    }
    *folder = from_java(e, path);
    e->DeleteLocalRef(path);
    SDL_Log("Android diagnostics: app-private game folder resolved");
    return !folder->empty();
}

/// Returns the app-private game folder only after it has been imported.
///
/// @param folder receives the existing absolute game folder
/// @return true when the destination already exists as a directory
bool default_game_folder(void*, std::string* folder) noexcept {
    if (!game_folder(nullptr, folder))
        return false;

    struct stat status{};

    return stat(folder->c_str(), &status) == 0 && S_ISDIR(status.st_mode);
}

/// Gives the missing-game notice Android's picker instruction.
const char* missing_advice(void*) noexcept {
    return "Choose your Total Annihilation folder with Android's folder picker.";
}

/// Labels the notice action that lets the player choose the folder.
const char* check_again(void*) noexcept {
    return "Choose game folder";
}

/// Opens Android's document picker for a game or additions folder.
///
/// @param kind the folder the engine needs
/// @param done receives the pick on Android's UI thread
/// @param userdata the engine's waiting screen
void show_picker(void*, PickKind kind, PickerDone done, void* userdata) noexcept {
    if ((kind != PickKind::game_folder && kind != PickKind::additions_folder) || done == nullptr)
        return;
    SDL_Log("Android diagnostics: game-file folder picker requested");
    bool already_open = false;
    {
        const std::lock_guard<std::mutex> lock(picker.mutex);
        already_open = picker.done != nullptr;
        if (!already_open) {
            picker.done = done;
            picker.userdata = userdata;
        }
    }
    if (already_open) {
        done(userdata, {}, false, "a folder picker is already open");
        return;
    }
    JNIEnv* e = env();
    LocalRef app_ref(e, activity());
    jobject app = app_ref.get();
    if (e == nullptr || app == nullptr) {
        {
            const std::lock_guard<std::mutex> lock(picker.mutex);
            picker.done = nullptr;
        }
        done(userdata, {}, false, "Android's folder picker is not available");
        return;
    }
    e->CallVoidMethod(app, method(e, app, "oaShowGameFolderPicker", "()V"));
    if (e->ExceptionCheck()) {
        e->ExceptionClear();
        {
            const std::lock_guard<std::mutex> lock(picker.mutex);
            picker.done = nullptr;
        }
        done(userdata, {}, false, "Android could not open its folder picker");
    }
}

/// Gives an Android picker result to the waiting engine screen.
void picker_result(JNIEnv* e, jclass, jobjectArray paths, jstring error) {
    PickerDone done{};
    void* userdata{};
    {
        const std::lock_guard<std::mutex> lock(picker.mutex);
        done = picker.done;
        userdata = picker.userdata;
        picker.done = nullptr;
        picker.userdata = nullptr;
    }
    if (done == nullptr)
        return;
    std::vector<std::string> values;
    if (paths != nullptr) {
        const jsize n = e->GetArrayLength(paths);
        values.reserve(static_cast<std::size_t>(n));
        for (jsize i = 0; i < n; ++i) {
            auto value = static_cast<jstring>(e->GetObjectArrayElement(paths, i));
            values.push_back(from_java(e, value));
            e->DeleteLocalRef(value);
        }
    }
    const std::string reason = from_java(e, error);
    done(userdata, values, false, reason.empty() ? nullptr : reason.c_str());
}

/// Keeps a persisted document grant available for interrupted import recovery.
void release_source(void*, const char*) noexcept {
}

/// Lists a provider folder at the depth the engine requested.
///
/// @param path the persisted SAF source alias
/// @param depth folders below `path` to list
/// @param entry receives one relative source entry
/// @param userdata passed to `entry`
/// @param error receives the provider's failure reason
/// @return true when Android listed the source
bool list_source(
    void*,
    const char* path,
    uint32_t depth,
    void (*entry)(void*, const SourceEntry&),
    void* userdata,
    std::string* error
) noexcept {
    try {
        SDL_Log("Android diagnostics: provider-backed game-file listing started");
        JNIEnv* e = env();
        LocalRef app_ref(e, activity());
        jobject app = app_ref.get();
        if (e == nullptr || app == nullptr || path == nullptr || entry == nullptr)
            return false;
        jstring source = e->NewStringUTF(path);
        jobjectArray values = static_cast<jobjectArray>(e->CallObjectMethod(
            app,
            method(e, app, "oaListSafSource", "(Ljava/lang/String;I)[Ljava/lang/String;"),
            source,
            static_cast<jint>(depth)
        ));
        e->DeleteLocalRef(source);
        if (e->ExceptionCheck() || values == nullptr) {
            e->ExceptionClear();
            if (error)
                *error = "Android could not list the selected folder";
            return false;
        }
        const jsize count = e->GetArrayLength(values);
        if (count >= 2) {
            auto first = static_cast<jstring>(e->GetObjectArrayElement(values, 0));
            if (from_java(e, first) == "!error") {
                auto reason = static_cast<jstring>(e->GetObjectArrayElement(values, 1));
                if (error)
                    *error = from_java(e, reason);
                e->DeleteLocalRef(first);
                e->DeleteLocalRef(reason);
                e->DeleteLocalRef(values);
                return false;
            }
            e->DeleteLocalRef(first);
        }
        if (count % 6 != 0) {
            if (error)
                *error = "Android returned an incomplete folder listing";
            e->DeleteLocalRef(values);
            return false;
        }
        for (jsize i = 0; i < count; i += 6) {
            auto field = [&](jsize n) {
                return static_cast<jstring>(e->GetObjectArrayElement(values, i + n));
            };
            auto p = field(0), size = field(1), modified = field(2), folder = field(3),
                 link = field(4), remote = field(5);
            SourceEntry item;
            item.path = from_java(e, p);
            const std::string size_text = from_java(e, size);
            item.size_known = size_text != "-1";
            if (item.size_known)
                item.size = std::stoull(size_text);
            item.modified = std::stoll(from_java(e, modified));
            item.folder = from_java(e, folder) == "1";
            item.link = from_java(e, link) == "1";
            item.remote = from_java(e, remote) == "1";
            entry(userdata, item);
            e->DeleteLocalRef(p);
            e->DeleteLocalRef(size);
            e->DeleteLocalRef(modified);
            e->DeleteLocalRef(folder);
            e->DeleteLocalRef(link);
            e->DeleteLocalRef(remote);
        }
        e->DeleteLocalRef(values);
        return true;
    } catch (...) {
        if (error)
            *error = "Android could not read the selected folder listing";
        return false;
    }
}

/// Opens one SAF document and streams it through the engine's staged chunked copy.
///
/// @param file the import's planned source and staging destination
/// @param error receives the read or write failure
/// @return the chunked copy result
CopyOutcome copy_file(void*, const FileCopy& file, std::string* error) noexcept {
    SDL_Log("Android diagnostics: provider-backed game-file copy started");
    JNIEnv* e = env();
    LocalRef app_ref(e, activity());
    jobject app = app_ref.get();
    if (e == nullptr || app == nullptr || file.source == nullptr || file.copy == nullptr)
        return CopyOutcome::unreadable;
    jstring source = e->NewStringUTF(file.source);
    jobject descriptor = e->CallObjectMethod(
        app,
        method(e, app, "oaOpenSafSource", "(Ljava/lang/String;)Landroid/os/ParcelFileDescriptor;"),
        source
    );
    e->DeleteLocalRef(source);
    if (e->ExceptionCheck() || descriptor == nullptr) {
        e->ExceptionClear();
        if (error)
            *error = "Android could not open a file from the selected folder";
        SDL_LogError(
            SDL_LOG_CATEGORY_APPLICATION,
            "Android diagnostics: provider could not open imported file"
        );
        return CopyOutcome::unreadable;
    }
    jclass type = e->GetObjectClass(descriptor);
    const jint fd = e->CallIntMethod(descriptor, e->GetMethodID(type, "getFd", "()I"));
    if (e->ExceptionCheck() || fd < 0) {
        e->ExceptionClear();
        e->CallVoidMethod(descriptor, e->GetMethodID(type, "close", "()V"));
        e->DeleteLocalRef(descriptor);
        return CopyOutcome::unreadable;
    }
    const std::string readable = "/proc/self/fd/" + std::to_string(fd);
    FileCopy provider_file = file;
    provider_file.source_metadata_from_provider = true;
    const CopyOutcome outcome = file.copy(readable.c_str(), provider_file, error);
    SDL_Log(
        "Android diagnostics: provider-backed game-file copy finished with outcome %u",
        static_cast<unsigned>(outcome)
    );
    e->CallVoidMethod(descriptor, e->GetMethodID(type, "close", "()V"));
    e->DeleteLocalRef(type);
    e->DeleteLocalRef(descriptor);
    if (e->ExceptionCheck())
        e->ExceptionClear();
    return outcome;
}

} // namespace

/// Opens the app's Android diagnostics panel from the native game-files screen.
void show_diagnostics(void*) noexcept {
    JNIEnv* e = env();
    LocalRef app_ref(e, activity());
    jobject app = app_ref.get();
    if (e == nullptr || app == nullptr)
        return;
    e->CallVoidMethod(app, method(e, app, "oaShowDiagnostics", "()V"));
    if (e->ExceptionCheck()) {
        e->ExceptionClear();
        SDL_LogError(SDL_LOG_CATEGORY_APPLICATION, "Android diagnostics panel could not open");
    }
}

/// Installs Android's platform hooks before the game resolves its data directory.
void oa_extension_init_android_platform(oa::app::Extension*) {
    JNIEnv* e = env();
    if (e == nullptr)
        return;
    LocalRef app_ref(e, activity());
    jobject app = app_ref.get();
    if (app == nullptr)
        return;
    JNINativeMethod native{
        "nativePickerResult",
        "([Ljava/lang/String;Ljava/lang/String;)V",
        reinterpret_cast<void*>(picker_result)
    };
    LocalRef app_class(e, e->GetObjectClass(app));
    const jint registered = e->RegisterNatives(static_cast<jclass>(app_class.get()), &native, 1);
    if (registered != JNI_OK || e->ExceptionCheck()) {
        e->ExceptionClear();
        SDL_LogError(SDL_LOG_CATEGORY_APPLICATION, "Android game folder picker setup failed");
        return;
    }
    PlatformHooks platform{};
    platform.default_game_folder = default_game_folder;
    platform.missing_game_folder_advice = missing_advice;
    platform.game_folder_check_again = check_again;
    set_platform_hooks(platform);
    GameFilesHooks files{};
    files.capabilities = capabilities;
    files.show_diagnostics = show_diagnostics;
    files.game_folder = game_folder;
    files.show_picker = show_picker;
    files.release_source = release_source;
    files.list_source = list_source;
    files.copy_file = copy_file;
    set_game_files_hooks(files);
}
