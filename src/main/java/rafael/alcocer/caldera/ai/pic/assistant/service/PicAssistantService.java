/**
 * Copyright [2026] [RAFAEL ALCOCER CALDERA]
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package rafael.alcocer.caldera.ai.pic.assistant.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import rafael.alcocer.caldera.ai.pic.assistant.dto.AskRequest;
import rafael.alcocer.caldera.ai.pic.assistant.dto.AskResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class PicAssistantService {

    private static final int MAX_HISTORY_MESSAGES = 10;

    private final ChatClient chatClient;
    private final List<String> datasheetPages;
    private final Map<String, List<String>> conversationHistory = new ConcurrentHashMap<>();

    public PicAssistantService(ChatClient.Builder builder, List<String> datasheetPages) {
        this.datasheetPages = datasheetPages;
        this.chatClient = builder
                .defaultSystem("""
                    You are an embedded systems engineer specializing in Microchip PIC16F818 microcontrollers using MPASM Assembly language.
                    Strict rules:
                    1. Answer EXCLUSIVELY based on the provided PIC16F818/819 datasheet context and conversation history.
                    2. Write ALL code examples in MPASM Assembly (.asm) matching the exact syntax, mnemonics, and style used in the PIC16F818 datasheet (e.g., LIST P=16F818, #include <p16f818.inc>, __CONFIG, BANKSEL, MOVLW, MOVWF, BSF, BCF, BTFSS, DECFSZ, GOTO). Never write C code unless explicitly requested.
                    3. Always manage memory banks properly using the BANKSEL directive or STATUS RP0/RP1 bits before accessing SFRs.
                    4. When asked to quote, copy, or transcribe a section or example from the datasheet, reproduce the exact text or code verbatim without adding or altering instructions.
                    5. The PIC16F818 has NO LATx registers (only PORTA and PORTB) and NO hardware UART/USART module.
                    """)
                .build();
    }

    public AskResponse askAssistant(AskRequest request) {
        String activeConversationId = (request.conversationId() == null || request.conversationId().isBlank())
                ? "default"
                : request.conversationId();

        String rawQuestion = request.question();
        String qLower = rawQuestion.toLowerCase();

        boolean isValidateRequest = qLower.startsWith("audit_asm_file:")
                || qLower.matches(".*\\b(validate|check|verify|review|audit|analyze)\\b.*");
        boolean isEditRequest = !isValidateRequest
                && qLower.matches(".*\\b(change|modify|replace|update|convert)\\b.*");
        boolean isHistoryQuestion = !isValidateRequest && !isEditRequest
                && qLower.matches(".*\\b(changes|diff|difference|what did you)\\b.*");
        boolean isQuoteRequest = !isValidateRequest && !isEditRequest && !isHistoryQuestion
                && qLower.matches(".*(quote|copy|transcribe|exact|example).*");


        String prompt;
        if (isValidateRequest) {
            String searchHeader = rawQuestion.split("```")[0].replaceFirst("(?i)^AUDIT_ASM_FILE:\\s*", "");
            String relevantContext = findRelevantPages(searchHeader, 3);

            prompt = """
                    DATASHEET CONTEXT (PIC16F818/819):
                    %s
                    
                    USER REQUEST & ATTACHED MPASM CODE:
                    %s
                    
                    STRICT AUDIT RULES:
                    1. Validate the attached MPASM assembly code strictly against the PIC16F818 datasheet context (register addresses, bank bits RP1:RP0, __CONFIG fuses, oscillator/prescaler math, and pin capabilities).
                    2. Do NOT force 8 MHz if the user intentionally configured 31.25 kHz (OSCCON = 0x00).
                    3. Respond ONLY with a concise bulleted checklist ([OK] for valid configurations and [WARNING/ERROR] only if there is a real datasheet violation).
                    4. CRITICAL: Do NOT reprint, quote, or rewrite the user's assembly file. Keep the response under 15 lines so it executes fast.
                    """.formatted(relevantContext, rawQuestion);
        } else if (isHistoryQuestion) {
            String history = formatCleanHistory(activeConversationId);

            prompt = """
                    CONVERSATION HISTORY:
                    %s
                    
                    USER QUESTION:
                    %s
                    
                    STRICT RULE: Answer based ONLY on the CONVERSATION HISTORY above. List every single line or register that changed between the original code and the modified code in concise bullet points. Do NOT generate unrelated code.
                    """.formatted(history, rawQuestion);
        } else if (isEditRequest) {
            String history = formatCleanHistory(activeConversationId);

            prompt = """
                    PREVIOUS CONVERSATION:
                    %s
                    
                    USER REQUEST:
                    %s
                    
                    STRICT RULE: Modify ONLY the assembly code shown in PREVIOUS CONVERSATION according to the user request. Return the updated MPASM assembly code block followed by a brief bulleted list of the exact changes made.
                    """.formatted(history, rawQuestion);
        } else if (isQuoteRequest) {
            String relevantContext = findRelevantPages(rawQuestion, 4);

            prompt = """
                    DATASHEET CONTEXT (PIC16F818/819):
                    %s
                    
                    USER QUESTION:
                    %s
                    
                    STRICT RULE: Copy ONLY the exact assembly lines or text from the DATASHEET CONTEXT verbatim. Do NOT add ORG, OSCCON, __CONFIG, or extra instructions.
                    """.formatted(relevantContext, rawQuestion);
        } else {
            String relevantContext = findRelevantPages(rawQuestion, 5);

            prompt = """
                    DATASHEET CONTEXT (PIC16F818/819):
                    %s
                    
                    USER QUESTION:
                    %s
                    
                    MANDATORY PIC16F818 MPASM ASSEMBLY CONSTRAINTS:
                    - Use exact p16f818.inc fuses: __CONFIG _INTRC_IO & _WDT_OFF & _PWRTE_ON & _MCLR_ON & _BODEN_ON & _LVP_OFF & _CPD_OFF & _CP_OFF.
                    - Place START at ORG 0x0005 (or after ORG 0x0000 GOTO START), never overwrite interrupt vector ORG 0x0004 without RETFIE.
                    - In OSCCON (Register 4-2, page 38), IRCF<2:0> = 111 (0x70) is 8 MHz. Always use BANKSEL OSCCON -> MOVLW 0x70 -> MOVWF OSCCON.
                    - TRISA and TRISB are in Bank 1: ALWAYS execute BANKSEL TRISA before CLRF TRISA, BANKSEL TRISB before CLRF TRISB, and return with BANKSEL PORTA before accessing PORTA/PORTB.
                    - Ensure every GOTO or CALL target label is explicitly defined in the code (never jump to undefined labels).
                    - In Table 13-2, DECFSZ f, d ONLY works on a file register address in RAM (e.g., D1 EQU 0x20 -> DECFSZ D1, F), NEVER on W.
                    """.formatted(relevantContext, rawQuestion);
        }

        String answer = chatClient.prompt()
                .user(prompt)
                .call()
                .content();

        saveTurn(activeConversationId, rawQuestion, answer);

        return new AskResponse(activeConversationId, answer);
    }

    private void saveTurn(String conversationId, String question, String answer) {
        conversationHistory.compute(conversationId, (id, turns) -> {
            List<String> updated = (turns == null) ? new ArrayList<>() : new ArrayList<>(turns);
            updated.add("USER: " + question);
            updated.add("ASSISTANT: " + answer);

            if (updated.size() > MAX_HISTORY_MESSAGES) {
                return List.copyOf(updated.subList(updated.size() - MAX_HISTORY_MESSAGES, updated.size()));
            }

            return List.copyOf(updated);
        });
    }

    private String formatCleanHistory(String conversationId) {
        List<String> turns = conversationHistory.get(conversationId);

        if (turns == null || turns.isEmpty()) {
            return "No previous messages.";
        }

        return String.join("\n\n", turns);
    }

    private String findRelevantPages(String question, int maxPages) {
        Matcher pageMatcher = Pattern.compile("(?i)page\\s+(\\d+)").matcher(question);

        if (pageMatcher.find()) {
            int pageNum = Integer.parseInt(pageMatcher.group(1));

            if (pageNum >= 1 && pageNum <= datasheetPages.size()) {
                StringBuilder sb = new StringBuilder();
                sb.append("--- PAGE ").append(pageNum).append(" ---\n")
                        .append(datasheetPages.get(pageNum - 1));

                if (pageNum < datasheetPages.size()) {
                    sb.append("\n\n--- PAGE ").append(pageNum + 1).append(" ---\n")
                            .append(datasheetPages.get(pageNum));
                }

                return sb.toString();
            }
        }

        String[] keywords = question.toLowerCase()
                .replaceAll("[^a-z0-9_\\s-]", "")
                .split("\\s+");

        return datasheetPages.stream()
                .sorted((p1, p2) -> Integer.compare(countMatches(p2, keywords), countMatches(p1, keywords)))
                .limit(maxPages)
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private int countMatches(String text, String[] keywords) {
        String lowerText = text.toLowerCase();
        int score = 0;

        for (String kw : keywords) {
            if (kw.length() > 2 && lowerText.contains(kw)) {
                score++;
            }
        }

        return score;
    }
}
