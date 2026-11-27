# 10 — Local Models, Offline Inference and Hardware Fit

## 1. Separate inference from execution

A model generates language and tool proposals. A runtime validates and executes tools. A local model does not automatically provide local file access, desktop control, speech recognition, web access or memory. HEADING needs a model adapter and a separately secured tool runtime.

## 2. Android local runtime research

### LiteRT-LM
Google's LiteRT-LM docs describe on-device LLM execution on Android and custom function/tool integration. Evaluate it for local chat and limited tool workflows. This is a native backend/runtime option and does not change HTML/CSS/JS UI requirement.
- https://developers.google.com/edge/litert-lm
- https://developers.google.com/edge/litert-lm/android
- https://developers.google.com/edge/litert/overview

### Google ADK Kotlin
The ADK Kotlin repository documents agent integrations including LiteRT-LM and Firebase AI. Evaluate version maturity, license, Android constraints and actual tool-calling support before adoption. It is backend research, not a Compose UI requirement.
- https://github.com/google/adk-kotlin

### Older MediaPipe LLM inference
Google's documentation marks older MediaPipe LLM Inference as maintenance-oriented and directs developers toward LiteRT-LM. Avoid starting a long-lived new integration on legacy API without a migration reason.
- https://ai.google.dev/edge/mediapipe/solutions/genai/llm_inference/android

## 3. Desktop model runtimes

- Ollama: convenient local model lifecycle/API — https://ollama.com/ and https://ollama.com/blog/tool-support
- llama.cpp: GGUF inference, local server, quantization and OpenAI-compatible routes — https://github.com/ggml-org/llama.cpp and https://github.com/ggml-org/llama.cpp/tree/master/tools/server
- Open Interpreter: useful local computer/shell agent research, but inspect defaults and sandbox/approval design — https://github.com/openinterpreter/openinterpreter

## 4. Model capability evaluation

Benchmark tool-call schema adherence, tool selection, argument accuracy, multi-step planning, recovery, Hindi/Hinglish, vision if needed, context, first-token latency, sustained speed, RAM, thermals, battery, prompt-injection resistance and honest capability refusal. Separate roles may use different models: small chat, embeddings, transcription, vision, and larger desktop agent.

## 5. Six-GB Android constraint

The HEADING device context includes 6 GB RAM; OS, WebView, audio and other applications also consume memory. Weights, KV cache, vision encoder, context and tool schemas add more. Start with a small quantized model and measure before promising tool execution. Keep context compact; unload model when needed; begin with FTS before large vector models; let paired desktop handle heavier local models; avoid sending huge DOM/screenshot payloads to phone model. Measure heat, battery, OOM and repeated task success.

Do not claim a 26B model fits a mid-range 6 GB phone. Aura's local model report describes its larger tested desktop model with high-end PC memory/VRAM, not a phone.

## 6. Hybrid routing indicators

- `On-device model — offline`
- `Paired Ubuntu model — LAN/local`
- `Paired Windows model — LAN/local`
- `Cloud model — internet`
- `No model available`

Offline-only disables cloud fallback. A paired desktop model may work locally while Android is the UI. Do not silently transmit screen frames or private text to cloud vision.

## 7. Tool calling evaluation

For each candidate model record valid schema rate, correct tool selection, parameter accuracy, safe rejection rate, task success after verification, tool steps/retries, latency/memory, unsafe attempted calls and false success claims. Text answer quality alone is insufficient approval for autonomous writes.
