package com.loopbase.evidence;

import com.loopbase.kernel.notification.OutboundSender;
import com.loopbase.platform.LoopBaseApplication;
import java.nio.file.*;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.*;

/** Isolated artificial process-recovery fixture; never packaged into the application. */
public class Wp71Native {
    public static void main(String[] args) {
        var app=new SpringApplication(LoopBaseApplication.class,Fixture.class);
        app.setAdditionalProfiles("local","wp71-native-fixture");app.run(args);
    }
    @Configuration @Profile("wp71-native-fixture") static class Fixture {
        @Bean @Primary OutboundSender witnessedLocalSender() {
            return message->{
                var folder=Path.of("/tmp/loopbase-wp71-native-20261029");
                try {
                    Files.writeString(folder.resolve("provider-witness.jsonl"),"{\"attempt\":"+message.attemptId()+"}\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                    long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(120);
                    while(Files.exists(folder.resolve("pause-provider")) && System.nanoTime()<deadline)Thread.sleep(100);
                    return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"WP71_SIMULATION");
                }catch(Exception error) {
                    if(error instanceof InterruptedException)Thread.currentThread().interrupt();
                    return new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"WP71_INTERRUPTED");
                }
            };
        }
    }
}
