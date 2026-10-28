package com.loopbase.evidence;

import com.loopbase.kernel.briefing.TextOrganizer;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.*;
import com.loopbase.platform.LoopBaseApplication;

/** Copied alone with SyntheticOrganizer to an isolated launcher classpath; never packaged in production. */
public class Wp42Native {
    public static void main(String[] args){var app=new SpringApplication(LoopBaseApplication.class,Fixture.class);app.setAdditionalProfiles("local","wp42-native-fixture");app.run(args);}
    @Configuration @Profile("wp42-native-fixture") static class Fixture { @Bean @Primary TextOrganizer nativeSyntheticOrganizer(){return new SyntheticOrganizer();} }
}
