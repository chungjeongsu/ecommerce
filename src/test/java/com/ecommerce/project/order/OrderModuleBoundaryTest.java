package com.ecommerce.project.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrderModuleBoundaryTest {
    private static final Path ROOT = Path.of("src/main/java/com/ecommerce/project");
    private static final Pattern REFERENCE = Pattern.compile("\\bcom\\.ecommerce\\.project\\.([a-z]+)\\.([a-zA-Z_$][\\w$]*)(?:\\.[\\w$*]+)*");
    private static final List<String> MODULES = List.of("order", "payment", "inventory", "product", "user");

    @Test
    @DisplayName("다른 도메인 모듈은 공개 API로만 참조한다")
    void otherModulesAreReferencedOnlyThroughApi() throws IOException {
        // given
        List<String> violations = new ArrayList<>();
        // when
        try (Stream<Path> files = Files.walk(ROOT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String sourceModule = ROOT.relativize(file).getName(0).toString();
                if (!MODULES.contains(sourceModule)) continue;
                Matcher references = REFERENCE.matcher(withoutCommentsAndStrings(Files.readString(file)));
                while (references.find()) {
                    String target = references.group(1);
                    if (MODULES.contains(target) && !target.equals(sourceModule) && !references.group(2).equals("api")) {
                        violations.add(file + ": " + references.group());
                    }
                }
            }
        }
        // then
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("주문 공개 계약은 내부 타입을 노출하지 않는다")
    void orderContractsDoNotReferenceInternalTypes() throws IOException {
        // given
        List<String> violations = new ArrayList<>();
        // when
        try (Stream<Path> files = Files.walk(ROOT.resolve("order/api"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher references = REFERENCE.matcher(withoutCommentsAndStrings(Files.readString(file)));
                while (references.find()) {
                    if (references.group(2).equals("internal")) violations.add(file + ": " + references.group());
                }
            }
        }
        // then
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("사용자 공개 계약은 내부 타입을 노출하지 않는다")
    void userContractsDoNotReferenceInternalTypes() throws IOException {
        // given
        List<String> violations = new ArrayList<>();
        // when
        try (Stream<Path> files = Files.walk(ROOT.resolve("user/api"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher references = REFERENCE.matcher(withoutCommentsAndStrings(Files.readString(file)));
                while (references.find()) {
                    if (references.group(2).equals("internal")) violations.add(file + ": " + references.group());
                }
            }
        }
        // then
        assertThat(violations).isEmpty();
    }

    private static String withoutCommentsAndStrings(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/|//[^\\r\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'", " ");
    }
}
