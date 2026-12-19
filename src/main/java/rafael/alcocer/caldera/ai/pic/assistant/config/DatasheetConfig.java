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
package rafael.alcocer.caldera.ai.pic.assistant.config;

import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.util.Arrays;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class DatasheetConfig {

    @Bean
    public List<String> datasheetPages() {
        var pdfResource = new ClassPathResource("docs/PIC16F818.pdf");
        String fullText = new TikaDocumentReader(pdfResource).get().get(0).getText();

        // Split by Microchip's footer marker ("DS39598F-page X") and filter trailing empty block
        List<String> pages = Arrays.stream(fullText.split("DS39598F-page\\s+\\d+"))
                .map(String::trim)
                .filter(text -> text.length() > 20)
                .toList();

        System.out.println("=== Loaded " + pages.size() + " clean datasheet pages via Apache Tika ===");
        return pages;
    }
}

