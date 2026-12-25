//! The parts of a phone that a computer running Azzroid does not have. Apps can ask for them and get
//! the answer that a phone without that part, or with it switched off, would give.
use super::app::{later, Job};
use super::widget::*;
use super::*;

const NO: Native = |_, _, _| NOTHING;
const SAME: Native = |_, a, _| Ok(a[0]);
const FALSE: Native = |_, _, _| z(false);
const EMPTY: Native = |vm, _, _| o(vm.str(""));
const LIST: Native = |vm, _, _| o(vm.list_of(vec![]));
macro_rules! sf { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); NOTHING } } }

fn soon(vm: &mut Vm, to: Ref, sig: &str, arg: Option<u64>, ms: i64) { if to == 0 { return } let s = vm.str(sig); later(vm, Job::Call, [to as u64, s as u64, arg.is_some() as u64, arg.unwrap_or(0)], ms); }
/// Sounds are not played: a player says at once that it has reached the end, so that apps go on.
fn silent(vm: &mut Vm, p: Ref) { vm.report("sound".into()); if vm.get(p, "loops") == 0 { let l = r(vm.get(p, "doneL")); soon(vm, l, "onCompletion(Landroid/media/MediaPlayer;)V", Some(p as u64), 30) } }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    // Sound.
    g.def("android/media/MediaPlayer", ob, "", "doneL readyL errL loops ready", &[
        ("<init>", NO), ("create", |vm, _, _| { let p = vm.new("android/media/MediaPlayer", Data::None); vm.set(p, "ready", 1); o(p) }), ("setDataSource", NO), ("setAudioAttributes", NO), ("setAudioStreamType", NO), ("setVolume", NO), ("setLooping", sf!("loops")), ("isLooping", |vm, a, _| z(vm.get(r(a[0]), "loops") != 0)), ("setDisplay", NO), ("setSurface", NO), ("setWakeMode", NO), ("setScreenOnWhilePlaying", NO), ("prepare", |vm, a, _| { vm.set(r(a[0]), "ready", 1); NOTHING }),
        ("prepareAsync", |vm, a, _| { vm.set(r(a[0]), "ready", 1); let l = r(vm.get(r(a[0]), "readyL")); soon(vm, l, "onPrepared(Landroid/media/MediaPlayer;)V", Some(a[0]), 1); NOTHING }), ("start", |vm, a, _| { silent(vm, r(a[0])); NOTHING }), ("pause", NO), ("stop", NO), ("reset", NO), ("release", NO), ("seekTo", NO), ("isPlaying", FALSE), ("getDuration", |_, _, _| i(0)), ("getCurrentPosition", |_, _, _| i(0)), ("getAudioSessionId", |_, _, _| i(0)), ("getVideoWidth", |_, _, _| i(0)), ("getVideoHeight", |_, _, _| i(0)),
        ("setOnCompletionListener", sf!("doneL")), ("setOnPreparedListener", sf!("readyL")), ("setOnErrorListener", sf!("errL")), ("setOnInfoListener", NO), ("setOnBufferingUpdateListener", NO), ("setOnSeekCompleteListener", NO), ("setOnVideoSizeChangedListener", NO),
    ]);
    g.def("android/media/SoundPool", ob, "", "l n", &[("<init>", NO), ("load", |vm, a, _| { let n = vm.get(r(a[0]), "n") + 1; vm.set(r(a[0]), "n", n); let l = r(vm.get(r(a[0]), "l")); if l != 0 { vm.call(l, "onLoadComplete(Landroid/media/SoundPool;II)V", &[a[0], n, 0])?; } i(n as i32) }), ("setOnLoadCompleteListener", sf!("l")), ("play", |vm, _, _| { vm.report("sound".into()); i(1) }), ("stop", NO), ("pause", NO), ("resume", NO), ("autoPause", NO), ("autoResume", NO), ("release", NO), ("unload", |_, _, _| z(true)), ("setVolume", NO), ("setLoop", NO), ("setRate", NO)]);
    for (n, b, extra) in [("android/media/AudioAttributes", "android/media/AudioAttributes$Builder", "setUsage setContentType setFlags setLegacyStreamType"), ("android/media/AudioFocusRequest", "android/media/AudioFocusRequest$Builder", "setAudioAttributes setOnAudioFocusChangeListener setAcceptsDelayedFocusGain setWillPauseWhenDucked"), ("android/media/SoundPool", "android/media/SoundPool$Builder", "setMaxStreams setAudioAttributes"), ("android/media/AudioFormat", "android/media/AudioFormat$Builder", "setEncoding setSampleRate setChannelMask")] {
        if n != "android/media/SoundPool" { g.def(n, ob, "", "", &[]) }
        g.def(b, ob, "", "", &[("<init>", NO)]);
        for m in extra.split(' ') { g.add(b, &[(m, SAME)]) }
    }
    g.add("android/media/AudioAttributes$Builder", &[("build", |vm, _, _| o(vm.new("android/media/AudioAttributes", Data::None)))]);
    g.add("android/media/AudioFocusRequest$Builder", &[("build", |vm, _, _| o(vm.new("android/media/AudioFocusRequest", Data::None)))]);
    g.add("android/media/SoundPool$Builder", &[("build", |vm, _, _| o(vm.new("android/media/SoundPool", Data::None)))]);
    g.add("android/media/AudioFormat$Builder", &[("build", |vm, _, _| o(vm.new("android/media/AudioFormat", Data::None)))]);
    g.def("android/media/ToneGenerator", ob, "", "", &[("<init>", NO), ("startTone", |_, _, _| z(true)), ("stopTone", NO), ("release", NO)]);
    g.def("android/media/RingtoneManager", ob, "", "", &[("getDefaultUri", |vm, _, _| o(content::uri(vm, "content://settings/system/notification_sound"))), ("getRingtone", |vm, _, _| o(vm.new("android/media/Ringtone", Data::None)))]);
    g.def("android/media/Ringtone", ob, "", "", &[("play", NO), ("stop", NO), ("isPlaying", FALSE), ("setAudioAttributes", NO), ("setStreamType", NO)]);
    // Speech: there is no voice, and apps are told so.
    g.iface("android/speech/tts/TextToSpeech$OnInitListener", "", &[]);
    g.def("android/speech/tts/TextToSpeech", ob, "", "l u", &[("<init>", |vm, a, _| { soon(vm, r(a[2]), "onInit(I)V", Some(-1i32 as u32 as u64), 1); NOTHING }), ("speak", |_, _, _| i(-1)), ("playSilentUtterance", |_, _, _| i(-1)), ("stop", |_, _, _| i(0)), ("shutdown", NO), ("isSpeaking", FALSE), ("setLanguage", |_, _, _| i(-2)), ("isLanguageAvailable", |_, _, _| i(-2)), ("setPitch", |_, _, _| i(0)), ("setSpeechRate", |_, _, _| i(0)), ("setAudioAttributes", |_, _, _| i(0)), ("setOnUtteranceProgressListener", |_, _, _| i(0)), ("getDefaultEngine", EMPTY), ("getVoices", |vm, _, _| { let s = vm.new("java/util/HashSet", Data::None); util::map(vm, s); o(s) }), ("getEngines", LIST), ("setVoice", |_, _, _| i(-1))]);
    g.def("android/speech/tts/UtteranceProgressListener", ob, "", "", &[("<init>", NO), ("onStart", NO), ("onDone", NO), ("onError", NO), ("onStop", NO)]);
    // Vibration.
    let vib: &[(&'static str, Native)] = &[("vibrate", NO), ("cancel", NO), ("hasVibrator", FALSE), ("hasAmplitudeControl", FALSE), ("getDefaultVibrator", |vm, _, _| o(single(vm, "android/os/Vibrator")))];
    g.def("android/os/Vibrator", ob, "", "", vib);
    g.def("android/os/VibratorManager", ob, "", "", vib);
    let eff: Native = |vm, _, _| o(vm.new("android/os/VibrationEffect", Data::None));
    g.def("android/os/VibrationEffect", ob, "", "", &[("createOneShot", eff), ("createWaveform", eff), ("createPredefined", eff)]);
    // Places, telephones, other devices.
    g.def("android/location/LocationManager", ob, "", "", &[("isProviderEnabled", FALSE), ("isLocationEnabled", FALSE), ("getLastKnownLocation", NO), ("requestLocationUpdates", NO), ("requestSingleUpdate", NO), ("getCurrentLocation", NO), ("removeUpdates", NO), ("getProviders", LIST), ("getAllProviders", LIST), ("getBestProvider", NO)]);
    g.def("android/telephony/TelephonyManager", ob, "", "", &[("getDeviceId", NO), ("getImei", NO), ("getSubscriberId", NO), ("getSimSerialNumber", NO), ("getLine1Number", EMPTY), ("getNetworkOperator", EMPTY), ("getNetworkOperatorName", EMPTY), ("getSimOperator", EMPTY), ("getSimOperatorName", EMPTY), ("getSimCountryIso", EMPTY), ("getNetworkCountryIso", EMPTY), ("getPhoneType", |_, _, _| i(0)), ("getSimState", |_, _, _| i(1)), ("getNetworkType", |_, _, _| i(0)), ("getDataState", |_, _, _| i(0)), ("getCallState", |_, _, _| i(0)), ("listen", NO)]);
    g.def("android/bluetooth/BluetoothManager", ob, "", "", &[("getAdapter", NO), ("getConnectedDevices", LIST)]);
    g.def("android/bluetooth/BluetoothAdapter", ob, "", "", &[("getDefaultAdapter", NO)]);
    g.def("android/nfc/NfcAdapter", ob, "", "", &[("getDefaultAdapter", NO)]);
    g.def("android/hardware/usb/UsbManager", ob, "", "", &[("getDeviceList", |vm, _, _| { let m = vm.new("java/util/HashMap", Data::None); util::map(vm, m); o(m) }), ("getAccessoryList", NO), ("hasPermission", FALSE), ("requestPermission", NO)]);
    g.def("android/hardware/camera2/CameraManager", ob, "", "", &[("getCameraIdList", |vm, _, _| o(vm.array("[Ljava/lang/String;", vec![]))), ("setTorchMode", NO), ("registerTorchCallback", NO), ("registerAvailabilityCallback", NO)]);
    g.def("android/hardware/Camera", ob, "", "", &[("getNumberOfCameras", |_, _, _| i(0)), ("open", |vm, _, _| Err(vm.throw("java/lang/RuntimeException", "Fail to connect to camera service")))]);
    g.def("android/hardware/display/DisplayManager", ob, "", "", &[("getDisplays", |vm, _, m| { let d = single(vm, "android/view/Display"); o(vm.array("[Landroid/view/Display;", if m.argc() == 0 { vec![d] } else { vec![] })) }), ("getDisplay", |vm, _, _| o(single(vm, "android/view/Display"))), ("registerDisplayListener", NO), ("unregisterDisplayListener", NO)]);
    g.def("android/view/accessibility/AccessibilityManager", ob, "", "", &[("isEnabled", FALSE), ("isTouchExplorationEnabled", FALSE), ("getEnabledAccessibilityServiceList", LIST), ("addAccessibilityStateChangeListener", |_, _, _| z(true)), ("removeAccessibilityStateChangeListener", |_, _, _| z(true)), ("interrupt", NO)]);
    // Administration, downloads, jobs, storage, shortcuts.
    g.def("android/app/admin/DevicePolicyManager", ob, "", "", &[("isAdminActive", FALSE), ("isDeviceOwnerApp", FALSE), ("isProfileOwnerApp", FALSE), ("isLockTaskPermitted", FALSE), ("lockNow", NO), ("setLockTaskPackages", NO), ("removeActiveAdmin", NO), ("clearDeviceOwnerApp", NO), ("addUserRestriction", NO), ("clearUserRestriction", NO), ("setKeyguardDisabled", FALSE), ("setStatusBarDisabled", FALSE), ("getActiveAdmins", NO), ("reboot", NO)]);
    g.def("android/app/admin/DeviceAdminReceiver", "android/content/BroadcastReceiver", "", "", &[("<init>", NO), ("onReceive", NO), ("onEnabled", NO), ("onDisabled", NO), ("onDisableRequested", NO), ("onLockTaskModeEntering", NO), ("onLockTaskModeExiting", NO), ("onProfileProvisioningComplete", NO)]);
    g.def("android/app/DownloadManager", ob, "", "", &[("enqueue", |vm, _, _| { vm.report("downloads".into()); l(0) }), ("remove", |_, _, _| i(0)), ("query", NO)]);
    g.def("android/app/job/JobScheduler", ob, "", "", &[("schedule", |vm, _, _| { vm.report("scheduled jobs".into()); i(1) }), ("cancel", NO), ("cancelAll", NO), ("getAllPendingJobs", LIST), ("getPendingJob", NO)]);
    g.def("android/app/job/JobInfo", ob, "", "", &[]);
    g.def("android/app/job/JobInfo$Builder", ob, "", "", &[("<init>", NO), ("setRequiredNetworkType", SAME), ("setRequiresCharging", SAME), ("setRequiresDeviceIdle", SAME), ("setPeriodic", SAME), ("setPersisted", SAME), ("setMinimumLatency", SAME), ("setOverrideDeadline", SAME), ("setExtras", SAME), ("setBackoffCriteria", SAME), ("build", |vm, _, _| o(vm.new("android/app/job/JobInfo", Data::None)))]);
    g.def("android/os/storage/StorageManager", ob, "", "", &[("getStorageVolumes", LIST), ("getPrimaryStorageVolume", NO), ("getAllocatableBytes", |_, _, _| l(1 << 30))]);
    g.def("android/content/pm/ShortcutManager", ob, "", "", &[("setDynamicShortcuts", |_, _, _| z(true)), ("addDynamicShortcuts", |_, _, _| z(true)), ("getDynamicShortcuts", LIST), ("getPinnedShortcuts", LIST), ("removeAllDynamicShortcuts", NO), ("isRequestPinShortcutSupported", FALSE), ("requestPinShortcut", FALSE), ("reportShortcutUsed", NO)]);
    g.add("android/media/AudioManager", &[("setStreamVolume", NO), ("adjustVolume", NO), ("adjustStreamVolume", NO), ("setMode", NO), ("getMode", |_, _, _| i(0)), ("isMusicActive", FALSE), ("abandonAudioFocusRequest", |_, _, _| i(1)), ("playSoundEffect", NO), ("setRingerMode", NO), ("isSpeakerphoneOn", FALSE), ("setSpeakerphoneOn", NO), ("isStreamMute", FALSE), ("getProperty", NO)]);
    crate::net::status::register(g);
}
