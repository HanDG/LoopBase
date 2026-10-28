package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.core.env.Environment;

/** Startup snapshot. Never serialize settings or include credentials in fingerprints. */
public final class AiSettings {
    public final String mode,provider,baseUrl,model,currency,thinking,runId;
    public final boolean jsonOutput;
    public final int maxOutput,maxInput,maxCalls;
    public final BigDecimal dailyLimit,testLimit,inputRate,outputRate;
    private final String apiKey;
    public AiSettings(Environment env){
        mode=env.getProperty("loopbase.ai.mode","disabled");provider=env.getProperty("loopbase.ai.provider","");
        baseUrl=env.getProperty("loopbase.ai.base-url","").replaceAll("/+$","");model=env.getProperty("loopbase.ai.model","");
        apiKey=env.getProperty("loopbase.ai.api-key","");currency=env.getProperty("loopbase.ai.budget.currency","");
        thinking=env.getProperty("loopbase.ai.thinking","omit");jsonOutput=Boolean.parseBoolean(env.getProperty("loopbase.ai.json-output","false"));
        runId=env.getProperty("loopbase.ai.test.run-id","wp42-no-live-run");
        maxOutput=integer(env,"max-output-tokens",1024);maxInput=integer(env,"pricing.max-input-tokens",0);maxCalls=integer(env,"test.max-calls",0);
        dailyLimit=decimal(env,"budget.daily-limit");testLimit=decimal(env,"test.cost-limit");inputRate=decimal(env,"pricing.input-per-million");outputRate=decimal(env,"pricing.output-per-million");
    }
    private static int integer(Environment e,String key,int fallback){try{return Integer.parseInt(e.getProperty("loopbase.ai."+key,Integer.toString(fallback)));}catch(Exception ex){return -1;}}
    private static BigDecimal decimal(Environment e,String key){try{return new BigDecimal(e.getProperty("loopbase.ai."+key,"0"));}catch(Exception ex){return BigDecimal.ZERO;}}
    public String credential(){return apiKey;}
    public String invalid(){return invalid(false);}
    public String invalid(boolean localHttpFixture){
        if(!mode.equals("real"))return "DISABLED";
        if(!provider.matches("[a-zA-Z0-9_-]{1,80}")||model.isBlank()||model.length()>160||apiKey.isBlank()||apiKey.contains("\n")||apiKey.contains("\r")||!thinking.matches("omit|disabled")||maxOutput<1||maxOutput>1024||maxInput<1||!runId.matches("[a-zA-Z0-9_-]{1,80}")||!currency.matches("[A-Z]{3}"))return "CONFIG";
        try{URI u=URI.create(baseUrl);if((!"https".equals(u.getScheme())&&!(localHttpFixture&&"http".equals(u.getScheme())))||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||u.getPath().endsWith("/chat/completions"))return "CONFIG";}catch(Exception e){return "CONFIG";}
        if(dailyLimit.signum()<=0||testLimit.signum()<=0||maxCalls<=0||inputRate.signum()<=0||outputRate.signum()<=0)return "BUDGET";
        return null;
    }
    public BigDecimal reserve(){return inputRate.multiply(BigDecimal.valueOf(maxInput)).add(outputRate.multiply(BigDecimal.valueOf(maxOutput))).movePointLeft(6);}
    public BigDecimal cost(long in,long out){return inputRate.multiply(BigDecimal.valueOf(in)).add(outputRate.multiply(BigDecimal.valueOf(out))).movePointLeft(6);}
    public String fingerprint(){return hash(provider+"\n"+baseUrl+"\n"+model+"\n"+jsonOutput+"\n"+thinking+"\n"+currency+"\n"+inputRate+"\n"+outputRate+"\n"+maxInput+"\n"+maxOutput+"\nprompt-1/schema-2/DENY_REAL_DATA");}
    public String pricing(ObjectMapper json){try{return json.writeValueAsString(Map.of("inputPerMillion",inputRate.toPlainString(),"outputPerMillion",outputRate.toPlainString(),"maxInput",Integer.toString(maxInput),"maxOutput",Integer.toString(maxOutput),"currency",currency));}catch(Exception e){throw new IllegalStateException("pricing serialization");}}
    public static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException("SHA-256 unavailable");}}
}
