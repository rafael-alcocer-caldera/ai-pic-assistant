# AI PIC16F818 Assembly Assistant (Spring AI + Ollama)

A 100% local Retrieval-Augmented Generation (RAG) chatbot built with **Java 21**, **Spring Boot 4**, and **Spring AI** that reads the official **Microchip PIC16F818/819 Datasheet (`DS39598F`)** and generates, quotes, validates, and modifies hardware-accurate **MPASM Assembly (`.asm`)** code using local **Ollama** models—with zero cloud API keys required.

## Motivation
> I'm a Backend Java / Spring / Spring Boot Developer.
> 
> I wanted to build this project as a Proof of Concept to truly test if **`AI`** could do it faster and accurately from scratch.  
> 
> If I had tried to do it entirely by myself, it probably would have taken me anywhere from 1 week to 1 month.
>
> The results were incredible!
>
> I knew nothing about RAGs, Spring AI, or AI-related tools beforehand—so I acted as a supervisor of technologies I didn't know, relying on my domain knowledge of the exact inputs and outputs to expect.
> 
> The **`AI`** did it all for me in a fraction of the time, and I was able to validate the results with my domain knowledge.
> 
> I used **Google Gemini** as an architecture and development co-pilot to build the foundation using **Spring Boot 4** and **Spring AI** in just a few hours, while I oversaw and corrected the hardware rules for the **PIC16F818** (such as memory banks, fuses, and non-existent registers). Within the application itself, the RAG engine runs 100% locally using **Ollama** with the `qwen2.5-coder:7b` model.

## Architecture & Tech Stack
* **Java 21** with Virtual Threads enabled (`spring.threads.virtual.enabled=true`) for non-blocking LLM I/O.
* **Spring Boot 4.1.0** & **Spring AI 2.1.0**.
* **Apache Tika (`TikaDocumentReader`)** for layout-aware extraction of multi-column PDF sections and register tables.
* **Thread-Safe Sliding-Window Memory (`ConcurrentHashMap`)** storing clean conversational turns (without raw PDF bloat) via `conversationId`.
* **HTTP Content Negotiation & Multipart File Upload** supporting `Accept: text/plain` (ready-to-copy `.asm` output), `Accept: application/json` (`AskResponse` DTO), and `multipart/form-data` `.asm` file auditing.
* **Ollama (`qwen2.5-coder:7b`)** running locally at `http://localhost:11434`.

## Design & PDF Parsing Considerations
Technical datasheets like Microchip's `DS39598F` feature multi-column layouts and dense register bitmaps that break standard PDF readers. Three architectural choices address this:

1. **Why Apache Tika (`TikaDocumentReader`) over `PagePdfDocumentReader`?**
   Standard PDFBox page readers extract text horizontally across the entire page width, merging left and right columns into unreadable lines. Apache Tika enables spatial block analysis over PDFBox, reconstructing reading order column-by-column in pure Java without requiring external Python/OCR dependencies.
2. **Page Segmentation via Microchip Footer Markers (`DS39598F-page X`)**
   Because `TikaDocumentReader` returns the entire document as a single continuous text stream, the ingestion layer splits the content using Microchip's unique footer identifier (`DS39598F-page \d+`). This preserves all 178 pages cleanly in memory, enabling both direct page lookups (e.g., *"page 39"*) and keyword-based retrieval without cutting register tables in half.
3. **Intent-Aware Prompt Routing & Clean Memory**
   Incoming requests are routed across five intents: code validation/auditing (`validate`/`check`/`audit`), verbatim datasheet quoting (`quote`/`copy`/`example`), surgical code editing (`change`/`modify`/`replace`), conversation diff auditing (`changes`/`diff`/`previous`), and greenfield assembly generation. Only clean user/assistant turns are stored in a thread-safe `ConcurrentHashMap` sliding window so large datasheet pages never overflow Ollama's `8192`-token context window.

## Hardware-Specific Guardrails
Unlike generic LLM prompts that hallucinate registers from newer PIC16F1xxx or PIC18F families, this assistant enforces strict PIC16F818 datasheet rules:
* Uses **MPASM Assembly** syntax (`#include <p16f818.inc>`, `__CONFIG`, `BANKSEL`, and the 35 valid 14-bit core instructions from Table 13-2).
* Prevents `LATx` register hallucinations (`LATA`/`LATB` do not exist on PIC16F818; uses `PORTA`/`PORTB`).
* Explicitly configures `OSCCON` (`0x70` for 8 MHz internal oscillator) and manages RAM bank switching via `BANKSEL`.
* Enforces Computed `GOTO` lookup table rules (`ADDWF PCL, F` + `RETLW`) per Section 2.3.1.

## Prerequisites
1. **Java 21+** and **Maven 3.9+**.
2. **Ollama** installed and running locally with the coding model pulled:
   ```bash
   ollama pull qwen2.5-coder:7b
   ```
3. Place the official Microchip datasheet at `src/main/resources/docs/PIC16F818.pdf`.

## Running the Application
```bash
./mvnw spring-boot:run
```

## Example API Workflows

### A. 3-Turn Stateful Session (`POST /api/pic/ask`)

#### 1. Extract an official example verbatim from the datasheet
```bash
curl --location 'http://localhost:8080/api/pic/ask' \
--header 'Content-Type: application/json' \
--header 'Accept: text/plain' \
--data '{
    "conversationId": "rac-session-1",
    "question": "Find EXAMPLE 5-1: INITIALIZING PORTA in the datasheet, copy ONLY the exact assembly code fragment and return it without extra code"
}'
```

This is the section in the datasheet that we want to extract:
<p>
    <img src="images/01.png" alt="EXAMPLE 5-1: INITIALIZING PORTA" width="600">
</p>

This is the assembly code fragment returned by the assistant:
````markdown
```assembly
BANKSEL PORTA ; select bank of PORTA
CLRF PORTA ; Initialize PORTA by
; clearing output
; data latches

BANKSEL ADCON1 ; Select Bank of ADCON1
MOVLW 0x06 ; Configure all pins
MOVWF ADCON1 ; as digital inputs
MOVLW 0xFF ; Value used to
; initialize data
; direction

MOVWF TRISA ; Set RA<7:0> as inputs
```
````

This is the Postman screenshot of the request and response:
<p>
    <img src="images/rac-01.png" alt="EXAMPLE 5-1: INITIALIZING PORTA 01" width="600">
</p>

#### 2. Modify the code in the same session (returns updated code + changelog)
```bash
curl --location 'http://localhost:8080/api/pic/ask' \
--header 'Content-Type: application/json' \
--header 'Accept: text/plain' \
--data '{
    "conversationId": "rac-session-1",
    "question": "Change PORTA to PORTB"
}'
```

This is the assembly code fragment returned by the assistant:
````markdown
```assembly
BANKSEL PORTB ; select bank of PORTB
CLRF PORTB ; Initialize PORTB by
; clearing output
; data latches

BANKSEL ADCON1 ; Select Bank of ADCON1
MOVLW 0x06 ; Configure all pins
MOVWF ADCON1 ; as digital inputs
MOVLW 0xFF ; Value used to
; initialize data
; direction

MOVWF TRISB ; Set RB<7:0> as inputs
```
**Changes Made:**
- `PORTA` was replaced with `PORTB`.
- `TRISA` was replaced with `TRISB`.
````

This is the Postman screenshot of the request and response:
<p>
    <img src="images/rac-02.png" alt="EXAMPLE 5-1: INITIALIZING PORTA 02" width="600">
</p>

#### 3. Audit the exact changes made against the original code
```bash
curl --location 'http://localhost:8080/api/pic/ask' \
--header 'Content-Type: application/json' \
--header 'Accept: text/plain' \
--data '{
    "conversationId": "rac-session-1",
    "question": "What changes did you do respect the original code?"
}'
```

This is the assembly code fragment returned by the assistant:
```assembly
- Replaced `PORTA` with `PORTB`.
- Replaced `TRISA` with `TRISB`.
```

This is the Postman screenshot of the request and response:
<p>
    <img src="images/rac-03.png" alt="EXAMPLE 5-1: INITIALIZING PORTA 03" width="600">
</p>

### B. Validate an `.asm` Source File (`POST /api/pic/upload-asm`)
Upload a sample file (such as `examples/blink-8mhz.asm`) to validate register addresses, bank switching, and configuration bits against the datasheet:

```bash
curl --location 'http://localhost:8080/api/pic/upload-asm' \
--header 'Accept: text/plain' \
--form 'file=@"examples/blink-8mhz.asm"' \
--form 'conversationId="asm-audit-1"' \
--form 'question="Validate this MPASM assembly file against the PIC16F818 datasheet"'
```

This is the Postman screenshot of the request and response:
<p>
    <img src="images/blink-8mhz.png" alt="Blink 8MHz" width="600">
</p>