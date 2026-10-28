package com.loopbase.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 内核墙（构建期强制，随 mvn test 运行）。
 *
 * 依据：内核规格 v19 §3 包根与依赖矩阵（含接缝 5「ArchUnit 两条通道层规则」v5 冻结）；
 * 身份规格 v19.1 §3a 无 SMS 结构不变量（实施计划 T0）。
 *
 * WP4.2 加入 assistant，仅通过 kernel 端口；pack / conversation 尚无实现。
 * kernel / channel 的既有规则与 T0 的 allowEmptyShould(true) 保留。
 */
class ArchitectureWallTest {

    @Test
    void assistantMustUseKernelPortsOnly() {
        noClasses().that().resideInAPackage("com.loopbase.assistant..")
                .should().dependOnClassesThat().resideInAnyPackage("com.loopbase.pack..", "com.loopbase.channel..", "com.loopbase.platform..")
                .check(productionClasses());
    }

    private static JavaClasses productionClasses() {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.loopbase");
    }

    /** 矩阵行 kernel：对 channel / assistant / pack.* / platform 全部 ✗（依赖倒置，只经端口）。 */
    @Test
    void kernelMustNotDependOnUpperLayers() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.loopbase.kernel..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.loopbase.channel..",
                        "com.loopbase.assistant..",
                        "com.loopbase.pack..",
                        "com.loopbase.platform..")
                .allowEmptyShould(true)
                .because("内核规格 §3 矩阵行 kernel 对上四层全部禁止，依赖倒置只经端口");
        rule.check(productionClasses());
    }

    /**
     * 矩阵行 channel（除 conversation）：→ assistant ✗ 与 → channel.conversation ✗
     * （两条 v5 冻结规则）、→ pack.* ✗、→ platform ✗——channel 只依赖 kernel 与普通 channel 公共设施。
     */
    @Test
    void channelMustNotDependOnForbiddenPackages() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.loopbase.channel..")
                .and().resideOutsideOfPackages("com.loopbase.channel.conversation..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.loopbase.assistant..",
                        "com.loopbase.channel.conversation..",
                        "com.loopbase.pack..",
                        "com.loopbase.platform..")
                .allowEmptyShould(true)
                .because("内核规格 §3 两条 v5 冻结通道层规则 + 矩阵行 channel：只依赖 kernel 与普通 channel 公共设施");
        rule.check(productionClasses());
    }

    /** 无 SMS 结构断言 1：com.loopbase 下不存在 SmsSender / SmsCodeService（含变体命名）。 */
    @Test
    void noSmsSenderOrSmsCodeServiceClasses() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.loopbase..")
                .should().haveNameMatching(".*Sms(Sender|CodeService).*")
                .because("无 SMS 结构不变量（身份规格 v19.1 §3a）：SmsSender/SmsCodeService 类不存在");
        rule.check(productionClasses());
    }

    /** 无 SMS 结构断言 2：channel.sms 包不存在（v19：本切片通道层无 sms 子包）。 */
    @Test
    void noChannelSmsPackage() {
        ArchRule rule = noClasses()
                .should().resideInAPackage("com.loopbase.channel.sms..")
                .because("无 SMS 结构不变量：channel.sms 子包不存在（v19）");
        rule.check(productionClasses());
    }

    /** 无 SMS 结构断言 3：pom 无短信 SDK 依赖（groupId/artifactId 坐标含 sms 即拒绝）。 */
    @Test
    void pomHasNoSmsDependency() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));
        Pattern coordinates = Pattern.compile("<(?:groupId|artifactId)>([^<]+)</");
        Matcher matcher = coordinates.matcher(pom);
        List<String> offenders = new ArrayList<>();
        while (matcher.find()) {
            if (matcher.group(1).toLowerCase().contains("sms")) {
                offenders.add(matcher.group(1));
            }
        }
        assertTrue(offenders.isEmpty(), "pom.xml 存在短信 SDK 坐标（无 SMS 结构不变量，v19）: " + offenders);
    }

    /** 无 SMS 结构断言 4：application*.yml 无 sms 配置键（含 loopbase.sms.mode 不存在）。 */
    @Test
    void applicationConfigHasNoSmsKeys() throws IOException {
        List<Path> ymls = new ArrayList<>();
        for (String dir : new String[] {"src/main/resources", "src/test/resources"}) {
            Path directory = Path.of(dir);
            if (!Files.isDirectory(directory)) {
                continue;
            }
            try (Stream<Path> files = Files.list(directory)) {
                files.filter(p -> p.getFileName().toString().matches("application.*\\.ya?ml"))
                        .forEach(ymls::add);
            }
        }
        assertFalse(ymls.isEmpty(), "未找到任何 application.yml——无法核对无 SMS 配置键");
        for (Path yml : ymls) {
            List<String> offending = Files.readAllLines(yml).stream()
                    .filter(line -> !line.trim().startsWith("#"))
                    .filter(line -> line.toLowerCase().contains("sms"))
                    .toList();
            assertTrue(offending.isEmpty(), yml + " 存在 sms 配置键（无 SMS 结构不变量，v19）: " + offending);
        }
    }
}
