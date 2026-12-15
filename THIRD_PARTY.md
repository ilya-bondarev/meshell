# Third-party notes

The APK build includes Java classes from this tree, Android resources, project startup assets (the compiled native broker, `start.sh`, and `mkshrc`), the offline MathJax bundle and the dictation executable described below. SDK/NDK build tools and the Android framework are not copied into the APK as libraries.

Except where otherwise marked, the project code and artwork are released under MIT-0 by their owner. External tools and services are separate dependencies, not part of the source archive: the Android SDK/NDK, a JDK, curl, OpenAI/ChatGPT, and the Codex client release metadata on npm. Keep their own licenses and service terms when provisioning or redistributing them.

**Settings → Packages** and `packages_install` download Termux packages, such as the Codex CLI (Apache-2.0), the GitHub CLI (MIT), git (GPL-2.0) and OpenJDK (GPL-2.0 with Classpath Exception), from `packages.termux.dev` onto the phone at run time. MeShell does not bundle or redistribute them; each keeps its own license, and Termux publishes the build sources at https://github.com/termux/termux-packages. The xz decoder in `XzStream` is original MeShell code. The pinned CI actions and Gitleaks binary are used only in CI.

The OAuth client identifier in `OpenAiClient` is public protocol configuration, not a private credential. It is not proof that use of a third-party service is authorized by its operator.

## Local dictation

- The APK includes a standalone ARM64 executable `libdictate.so` (the name permits Android to extract it), built from `native/dictate.c` and [tinyasr by dkaraush](https://github.com/dkaraush/tinyasr/tree/70dc7786290e6481693242ab9f296b6e446576e1). It is GPL-3.0-or-later; [COPYING](assets/tinyasr/COPYING) is also in the APK. MeShell launches it with a model, VAD and language and uses stdin/stdout. The APK contains no speech weights.
- Build inputs and checksums: `tools/voice.sh`. The static Rust archive is taken from the [Telegram Android JNI tree](https://github.com/TelegramMessenger/Telegram-Android/tree/4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7/TMessagesProj/jni). For the archive sources and build recipe, check out that revision with submodules, including `tinyasr`, and see `prebuild/build_rust_bundle.sh` and `rust-bundle/`. The final link uses section garbage collection. This is not a Telegram client or service.
- The user can download [tinyasr models](https://github.com/dkaraush/tinyasr/tree/70dc7786290e6481693242ab9f296b6e446576e1/models) from the same tinyasr revision. Upstream licenses the models under GPL-3.0-or-later and credits [Silero VAD](https://github.com/snakers4/silero-vad) (MIT), [ESPnet YODAS v3](https://huggingface.co/datasets/espnet/yodas3) ([CC BY 3.0](https://creativecommons.org/licenses/by/3.0/), see dataset card for sources) and [kotib.ai](https://kotib.ai/) for the Uzbek model.
- Do not distribute this APK as solely MIT-0. Before distribution retain licenses and notices, make complete corresponding source including build scripts and changes available under the applicable GPL terms, and review obligations for the combined distribution. Upstream requests app source publication when shipping the library or models. The links above identify inputs; they do not by themselves constitute a source distribution.

## Bundled formula renderer

`assets/mathjax/tex-svg-full.js` is MathJax 3.2.2, copyright the MathJax Consortium, Apache License 2.0; the upstream license is included at `assets/mathjax/LICENSE`. Source: https://github.com/mathjax/MathJax/tree/3.2.2 . Distribution: https://registry.npmjs.org/mathjax/-/mathjax-3.2.2.tgz . The npm archive SHA-512 (base64) is `Bt+SSVU8eBG27zChVewOicYs7Xsdt40qm4+UpHyX7k0/O9NliPc+x77k1/FEsPsjKPZGJvtRZM1vO+geW0OhGw==`; the extracted file SHA-256 is enforced by `RepositoryCheck`. This script is included in the APK for offline TeX-to-SVG; no external fonts or runtime CDN dependencies are bundled or fetched.
