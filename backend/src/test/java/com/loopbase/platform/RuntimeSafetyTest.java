package com.loopbase.platform;

import com.loopbase.channel.wechat.FakeMiniappSessionExchange;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.channel.wechat.WeChatPhoneAuthorization;
import com.loopbase.kernel.identity.service.MemberSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class RuntimeSafetyTest {
    private final ApplicationContextRunner contexts=new ApplicationContextRunner()
        .withUserConfiguration(RuntimeSafety.class, FakeMiniappSessionExchange.class, NotificationConfig.class)
        .withPropertyValues("loopbase.wechat.appid=unit-app","loopbase.wechat.secret=unit-secret-never-log",
            "spring.datasource.url=jdbc:postgresql://db:5432/loopbase","spring.datasource.username=app",
            "spring.datasource.password=unit-database-password");
    @Test void phoneProvidersAreMutuallyExclusiveAndDefaultClosed() {
        var beans=new ApplicationContextRunner().withBean(MemberSettings.class)
            .withUserConfiguration(LocalMemberPhoneAuthorization.class,WeChatPhoneAuthorization.class);
        beans.run(c->assertThat(c).hasSingleBean(LocalMemberPhoneAuthorization.class).doesNotHaveBean(WeChatPhoneAuthorization.class));
        beans.withPropertyValues("loopbase.member.phone-authorization-enabled=true")
            .run(c->assertThat(c).hasSingleBean(WeChatPhoneAuthorization.class).doesNotHaveBean(LocalMemberPhoneAuthorization.class));
    }
    @Test void deploymentCannotActivateSimulatedAuthentication() {
        contexts.withPropertyValues("loopbase.wechat.mode=fake")
            .run(c->assertThat(c).hasFailed());
    }
    @Test void simulationRequiresBothExplicitLocalAndExplicitMode() {
        contexts.withInitializer(c->c.getEnvironment().setActiveProfiles("local"))
            .withPropertyValues("loopbase.wechat.mode=fake","loopbase.notifications.mode=fake")
            .run(c->assertThat(c).hasNotFailed().hasSingleBean(FakeMiniappSessionExchange.class));
        contexts.run(c->assertThat(c).hasNotFailed().doesNotHaveBean(FakeMiniappSessionExchange.class));
    }
    @Test void mixedDeploymentAndLocalCannotBypassValidation() {
        contexts.withInitializer(c->c.getEnvironment().setActiveProfiles("deployment","local"))
            .withPropertyValues("loopbase.wechat.mode=fake").run(c->assertThat(c).hasFailed());
    }
    @ParameterizedTest @ValueSource(strings={"loopbase.wechat.mode=unknown","loopbase.notifications.mode=fake",
        "loopbase.notifications.mode=real","loopbase.member.fake-enabled=true","loopbase.member.fake-fixtures[0]=artificial",
        "loopbase.admin.miniapp-enabled=true","loopbase.member.phone-authorization-enabled=true"})
    void deploymentRejectsSimulationAndUnsupportedModes(String property) {
        contexts.withPropertyValues(property).run(c->assertThat(c).hasFailed());
    }
    @Test void realPhoneAuthorizationCanBeEnabledWithMatchingAppAndScene() {
        contexts.withPropertyValues("loopbase.member.phone-authorization-enabled=true",
            "loopbase.member.application-id=unit-app", "loopbase.member.scenes.entry=1")
            .run(c->assertThat(c).hasNotFailed());
    }
    @ParameterizedTest @ValueSource(strings={"loopbase.member.application-id=other",
        "loopbase.member.scenes.entry=0","loopbase.wechat.mode=fake",
        "loopbase.member.fake-enabled=true","loopbase.admin.miniapp-enabled=true"})
    void realPhoneAuthorizationRejectsUnsafeConfiguration(String unsafe) {
        contexts.withPropertyValues("loopbase.member.phone-authorization-enabled=true",
            "loopbase.member.application-id=unit-app","loopbase.member.scenes.entry=1",unsafe)
            .run(c->assertThat(c).hasFailed());
    }
    @Test void realPhoneAuthorizationRejectsLocalProfile() {
        contexts.withInitializer(c->c.getEnvironment().setActiveProfiles("local"))
            .withPropertyValues("loopbase.member.phone-authorization-enabled=true",
                "loopbase.member.application-id=unit-app","loopbase.member.scenes.entry=1")
            .run(c->assertThat(c).hasFailed());
    }
    @ParameterizedTest @ValueSource(strings={"loopbase.member.scenes.[bad@scene]=2",
        "loopbase.member.scenes.[aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa]=2"})
    void realPhoneAuthorizationRejectsInvalidSceneKeys(String invalid) {
        contexts.withPropertyValues("loopbase.member.phone-authorization-enabled=true",
            "loopbase.member.application-id=unit-app","loopbase.member.scenes.entry=1",invalid)
            .run(c->assertThat(c).hasFailed());
    }
    @ParameterizedTest @ValueSource(strings={"loopbase.wechat.appid=","loopbase.wechat.secret=",
        "spring.datasource.url=","spring.datasource.username=","spring.datasource.password=loopbase"})
    void requiredConfigurationFailsWithoutPrintingValues(String property) {
        contexts.withPropertyValues(property).run(c->{
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasStackTraceContaining("Unsafe or missing runtime configuration")
                .hasStackTraceContaining(property.split("=")[0]);
            assertThat(c.getStartupFailure()).hasStackTraceContaining("RuntimeSafety");
        });
    }
}
