# CPS AI: how to run it

## You need
- Windows PC (8 GB RAM is enough; close Chrome while building)
- Your Android phone (6 GB) and a USB data cable
- Internet for the first setup, and about 15 GB free disk space

## Steps
1. Install **Android Studio** from https://developer.android.com/studio (keep the default options).
2. Unzip `CPS-AI.zip`, for example to `C:\CPS-AI`.
3. In Android Studio choose **Open** and select the `CPS-AI` folder (the one with `settings.gradle.kts`). Click **Trust Project**.
4. Wait for **Gradle sync** to finish (first time can take 10 to 30 minutes). If it asks to install an SDK, click Install. If it offers to upgrade the Android Gradle Plugin, skip it.
5. On the phone: Settings > About phone > tap **Build number** 7 times. Then Developer options > turn on **USB debugging**.
6. Connect the phone and tap **Allow**. Do not use the emulator; it is too heavy for 8 GB.
7. Pick your phone at the top of Android Studio and press the green **Run** button.
8. In the app tap **Download model** (about 332 MB, use Wi-Fi). Wait until it says **Ready**.
9. Turn on **Airplane mode** and ask: `Explain PCA with an example`.
10. Tap **Add PDF**, choose a text PDF, and ask a question using words from it.

## Test checklist
| Try | Expected |
|---|---|
| Explain PCA (airplane mode) | Answer appears |
| Code mode: write a PyTorch training loop | Code appears |
| Who won the cricket match? | Refused |
| Question about your PDF | Answer with "Notes searched" and page numbers |

## If something fails
| Problem | Fix |
|---|---|
| Error mentions "Kotlin metadata version" | In `build.gradle.kts` change both `2.3.0` to the newer version named in the error |
| Gradle runs out of memory | Close other apps, then File > Invalidate Caches > Restart |
| Phone not listed | Use a data cable, set USB mode to File transfer |
| Download fails | Download the `.litertlm` file in the phone browser from https://huggingface.co/litert-community/Qwen3-0.6B-int4 (the "nothink" file), then tap **Import** |
| Any other red error | Copy the first error lines and send them to the AI assistant |

## What version 1 does not do
- Uses LiteRT-LM instead of llama.cpp (no C++ setup needed).
- PDF search is by keyword only, with no embeddings. Scanned PDFs do not work.
- Each question is answered on its own; chat history is not saved.
- The model is very small, so check its answers. Long answers may be cut off.
- The scope check is a simple keyword list in `Ai.kt`; it can be wrong.
- The downloaded file is not checksum-verified.
