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
package rafael.alcocer.caldera.ai.pic.assistant.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import rafael.alcocer.caldera.ai.pic.assistant.dto.AskRequest;
import rafael.alcocer.caldera.ai.pic.assistant.dto.AskResponse;
import rafael.alcocer.caldera.ai.pic.assistant.service.PicAssistantService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/pic")
public class PicAssistantController {

    private final PicAssistantService picAssistantService;

    public PicAssistantController(PicAssistantService picAssistantService) {
        this.picAssistantService = picAssistantService;
    }

    // 1. Returns clean, readable plain text / Markdown (ideal for Postman & copying .asm code)
    @PostMapping(
            value = "/ask",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    public String askAsText(@RequestBody AskRequest request) {
        return picAssistantService.askAssistant(request).answer();
    }

    // 2. Returns structured JSON (ideal for frontend apps or programmatic integrations)
    @PostMapping(
            value = "/ask",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public AskResponse askAsJson(@RequestBody AskRequest request) {
        return picAssistantService.askAssistant(request);
    }

    // 3. Upload an .asm source file directly to audit/validate against the datasheet
    @PostMapping(
            value = "/upload-asm",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    public String uploadAndAsk(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "conversationId", defaultValue = "asm-session") String conversationId,
            @RequestParam("question") String question) throws IOException {

        String asmContent = new String(file.getBytes(), StandardCharsets.UTF_8);
        String combinedQuestion = "AUDIT_ASM_FILE: " + question + "\n\n```assembly\n" + asmContent + "\n```";

        return picAssistantService.askAssistant(new AskRequest(conversationId, combinedQuestion)).answer();
    }
}
