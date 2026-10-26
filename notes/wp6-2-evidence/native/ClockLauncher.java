package wp62evidence;

import com.loopbase.platform.LoopBaseApplication;
import com.loopbase.kernel.notification.ReminderClock;
import java.nio.file.*;
import java.time.Instant;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringApplication;

/** Test-only launcher, outside the application jar: only reminder polling/claim time is replaceable. */
public class ClockLauncher {
    public static void main(String[] args){
        var app=new SpringApplication(LoopBaseApplication.class);
        app.addInitializers(context->{
            var env=context.getEnvironment();
            if(!"jdbc:postgresql://localhost:55432/loopbase_wp62_20261026".equals(env.getProperty("spring.datasource.url")) || !"fake".equals(env.getProperty("loopbase.wechat.mode")) || !"fake".equals(env.getProperty("loopbase.notifications.mode")))throw new IllegalStateException("WP62 isolated fake database only");
            context.addBeanFactoryPostProcessor(factory->factory.addBeanPostProcessor(new BeanPostProcessor(){
                @Override public Object postProcessAfterInitialization(Object bean,String name){
                    if(!(bean instanceof ReminderClock actual))return bean;
                    return new ReminderClock(null){@Override public Instant now(){
                        var path=Path.of("/tmp/loopbase-wp62-reminder-time");
                        try{return Files.exists(path)?Instant.parse(Files.readString(path).trim()):actual.now();}
                        catch(Exception error){throw new IllegalStateException("Invalid isolated reminder time",error);}
                    }};
                }
            }));
        });
        app.run(args);
    }
}
