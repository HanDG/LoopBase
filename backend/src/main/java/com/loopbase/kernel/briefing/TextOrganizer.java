package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.JsonNode;

/** Only synthetic test fixtures may reach an external text provider. */
public interface TextOrganizer {
    enum Origin { DATABASE, SYNTHETIC_FIXTURE }
    record Input(Origin origin,String kind,JsonNode facts) { }
    record Output(String content,String model,Long inputTokens,Long outputTokens) { }
    String unavailable(Origin origin);
    Output organize(Input input);
    default boolean simulated(){return false;}
    final class Failure extends RuntimeException {
        private final String code;
        public Failure(String code){super(code);this.code=code;}
        public String code(){return code;}
    }
}
