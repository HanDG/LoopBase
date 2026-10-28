package com.loopbase.evidence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.briefing.TextOrganizer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Test-classpath only. No HTTP client, credential access or external calls. */
public class SyntheticOrganizer implements TextOrganizer {
    public final AtomicInteger calls=new AtomicInteger();
    public volatile CountDownLatch entered,release;
    public volatile String failure;
    public volatile Input lastInput;
    private final ObjectMapper json=new ObjectMapper();
    public String unavailable(Origin origin){return null;}
    public boolean simulated(){return true;}
    public Output organize(Input input){
        lastInput=input;
        calls.incrementAndGet();
        if(entered!=null)entered.countDown();
        if(release!=null)try{if(!release.await(10,TimeUnit.SECONDS))throw new Failure("PROVIDER_TIMEOUT");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new Failure("PROVIDER_UNKNOWN");}
        if(failure!=null)throw new Failure(failure);
        String note=input.facts().path("N1").path("value").asText();
        if(note.contains("[测试失败]"))throw new Failure("PROVIDER_UNKNOWN");
        if(note.contains("[测试等待]"))try{Thread.sleep(1800);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new Failure("PROVIDER_UNKNOWN");}
        var result=json.createObjectNode();
        if(input.kind().equals("PATIENT_NOTE")){
            result.put("summary","备注提到：{{N1}}。可考虑查看原记录。");result.putArray("sourceRefs").add("N1");
            result.putArray("evidenceQuotes").addObject().put("sourceRef","N1").put("quote",note);
        }else{
            result.putArray("items").addObject().put("factText","已有登记的到期联系数量为{{F1}}。").put("suggestion","可考虑查看原记录").putArray("sourceRefs").add("F1");
        }
        return new Output(result.toString(),"synthetic-organizer",100L,50L);
    }
}
