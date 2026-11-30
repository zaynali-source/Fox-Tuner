# Fox Tuner

Nothing-OS inspired tuner for Snapdragon 8s Gen 3 (POCO F6 "peridot").

- **`app/` → Fox Tuner app**: the whole UI. Profiles (Battery / Normal / Performance / Extreme), frequency threshold, cluster priority, max frequency, WALT governor tuning (hispeed_freq, hispeed_load, target_load_shift, target_load_thresh), GPU, Cpuset, thermal profile, High Touch Sampling (per profile + global), Display (resolution + DPI with 20 s auto-revert), backup / restore.
- **`module/` → Fox Tuner Helper (KernelSU / APatch)**: no UI, very light. Applies the app's settings at boot. Also overlays the PowerHAL `powerhint.json` (toggle in the app).

## Install
1. Flash `FoxTuner-helper-*.zip`, reboot.
2. Install `FoxTuner-app-*.apk`, grant root.

Both are built by GitHub Actions and published on the Releases page.

Author: Zane

- **`overlay/` → Fox Overlay (optional, separate module)**: custom thermal configs + the same `powerhint.json`. Use either its powerhint or the helper's, not both.

## v4.2
- Full source reverted to the v2.0 code (engine and UI). Only the version number and the fixed signing key are new.

## v4.3
- New Scheduler tab (v2.0 engine): WALT up/down migrate (Auto keeps the ROM value, shows current values), input boost, and Cpuset moved here from the profile page.

## v4.4
- Input boost removed from the Scheduler tab (not added for now).
