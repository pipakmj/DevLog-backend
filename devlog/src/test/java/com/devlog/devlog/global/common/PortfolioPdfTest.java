package com.devlog.devlog.global.common;

import com.devlog.devlog.auth.entity.PortfolioEntity;
import com.devlog.devlog.auth.entity.PortfolioTemplate;
import com.devlog.devlog.auth.entity.ProjectEntity;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class PortfolioPdfTest {
    private final PdfGenerator pdf;

    PortfolioPdfTest() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        pdf = new PdfGenerator(engine, new ObjectMapper());
    }

    @ParameterizedTest
    @EnumSource(PortfolioTemplate.class)
    void rendersEachSectionOnceInTheChosenOrder(PortfolioTemplate template) throws Exception {
        var project = ProjectEntity.builder().title("DevLog").githubUrl("https://github.com/demo/front")
                .additionalGithubUrls("https://github.com/demo/api").build();
        var portfolio = PortfolioEntity.builder().project(project).portfolioTitle("작업 기록")
                .templateId(template).overview("Overview").roles("Contribution").metrics("Impact")
                .featuresJson("[{\"title\":\"Search\",\"description\":\"Filter\"}]")
                .techStackJson("[\"Java\"]").troubleshootsJson("[{\"issue\":\"Delay\",\"resolution\":\"Index\"}]")
                .imagesJson("null").updatedAt(LocalDateTime.of(2026, 1, 1, 12, 0)).build();

        try (var document = PDDocument.load(pdf.generatePdf(portfolio))) {
            String text = new PDFTextStripper().getText(document).replaceAll("(?U)\\s+", "");
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(text).contains("작업기록", "github.com/demo/front", "github.com/demo/api");
            for (String field : new String[]{"Java", "Overview", "Contribution", "Impact", "Search", "Delay", "Index"}) {
                assertThat(text).containsOnlyOnce(field);
            }
            switch (template) {
                case BASIC -> assertThat(text).containsSubsequence("Overview", "Contribution", "Impact");
                case CAREER -> assertThat(text).containsSubsequence("Impact", "Contribution", "Overview", "Java");
                case TECHNICAL -> assertThat(text).containsSubsequence("Java", "Delay", "Search", "Overview");
            }
        }
    }
}
