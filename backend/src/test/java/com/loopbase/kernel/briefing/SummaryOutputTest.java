package com.loopbase.kernel.briefing;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SummaryOutputTest {
    ObjectMapper json=new ObjectMapper();SummaryOutput validator=new SummaryOutput(json);
    SummarySource.Snapshot source(){ObjectNode facts=json.createObjectNode();facts.set("N1",json.createObjectNode().put("value","未接通，还未决定"));facts.set("F1",json.createObjectNode().put("value","9007199254740993"));ObjectNode refs=json.createObjectNode();refs.set("N1",json.createObjectNode().put("url","/pages/patients/patients?id=1"));return new SummarySource.Snapshot(1,1,"OWNER","PATIENT_NOTE",1L,TextOrganizer.Origin.SYNTHETIC_FIXTURE,facts,refs,"hash","2026-10-28","2026-10-28");}
    String valid(){return "{\"summary\":\"原话提到：{{N1}}。\",\"sourceRefs\":[\"N1\"],\"evidenceQuotes\":[{\"sourceRef\":\"N1\",\"quote\":\"未接通，还未决定\"}]}";}
    @Test void quoteAndReferencesRemainInspectable(){var parsed=validator.validate(valid(),source());assertFalse(parsed.toString().contains("未接通，还未决定"));var rendered=validator.render(parsed,source());assertEquals("未接通，还未决定",rendered.path("evidenceQuotes").get(0).path("quote").asText());assertEquals("原话提到：未接通，还未决定。",rendered.path("summary").asText());assertEquals("/pages/patients/patients?id=1",rendered.path("sources").get(0).path("url").asText());}
    @Test void joiningPunctuationDoesNotDuplicateSourceEndingsOrEditOriginalWords() throws Exception {
        var s=source();((ObjectNode)s.facts().path("N1")).put("value","先了解。仍未决定。");
        var n=(ObjectNode)json.readTree(valid());n.put("summary","记录显示{{N1}}，可考虑查看原记录。");((ObjectNode)n.path("evidenceQuotes").get(0)).put("quote","先了解。仍未决定。");
        var rendered=validator.render(validator.validate(n.toString(),s),s);
        assertEquals("记录显示先了解。仍未决定。可考虑查看原记录。",rendered.path("summary").asText());
        assertEquals("先了解。仍未决定。",rendered.path("evidenceQuotes").get(0).path("quote").asText());
    }
    @Test void evidenceMustQuoteTheNoteAndBelongToTheVisibleReferences() throws Exception {
        var node=(ObjectNode)json.readTree(valid());var quote=(ObjectNode)node.path("evidenceQuotes").get(0);quote.put("sourceRef","F1").put("quote","9007199254740993");
        assertThrows(TextOrganizer.Failure.class,()->validator.validate(node.toString(),source()));
    }
    @ParameterizedTest @ValueSource(strings={"已联系{{N1}}","已决定{{N1}}","从未{{N1}}","已消费{{N1}}","{{N1}}30Point","{{N1}}三位客户","{{N1}}\n新增10","{{UNKNOWN}}","<script>{{N1}}","{{N1}} https://example.org"})
    void fabricatedFactsAndInstructionsAreRejected(String sentence)throws Exception{var node=(ObjectNode)json.readTree(valid());node.put("summary",sentence);assertThrows(TextOrganizer.Failure.class,()->validator.validate(node.toString(),source()));}
    @Test void wrongQuoteUnknownFieldAndTrailingContentAreRejected()throws Exception{var node=(ObjectNode)json.readTree(valid());((ObjectNode)node.path("evidenceQuotes").get(0)).put("quote","已决定");String wrongQuote=node.toString();assertThrows(TextOrganizer.Failure.class,()->validator.validate(wrongQuote,source()));assertThrows(TextOrganizer.Failure.class,()->validator.validate(valid()+" {}",source()));node=(ObjectNode)json.readTree(valid());node.put("execute","transfer");String raw=node.toString();assertThrows(TextOrganizer.Failure.class,()->validator.validate(raw,source()));}
}
