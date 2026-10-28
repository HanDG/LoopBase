package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.*;

/** Mechanical checks do not prove free-language semantics; keep source quotes and manual golden review. */
public final class SummaryOutput {
    private static final Pattern TOKEN=Pattern.compile("\\{\\{([A-Z][0-9]+)}}");
    private final ObjectMapper json;
    public SummaryOutput(ObjectMapper json){this.json=json;}
    public JsonNode validate(String raw,SummarySource.Snapshot s){
        try{
            var reader=json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
            var node=reader.readTree(raw);if(raw.length()>6000)fail();
            if(s.kind().equals("PATIENT_NOTE")){
                fields(node,Set.of("summary","sourceRefs","evidenceQuotes"));
                sentence(node.path("summary"),node.path("sourceRefs"),s);
                if(!node.path("sourceRefs").toString().contains("\"N1\""))fail();
                if(!node.path("evidenceQuotes").isArray()||node.path("evidenceQuotes").isEmpty()||node.path("evidenceQuotes").size()>3)fail();
                boolean noteQuote=false;
                for(var quote:node.path("evidenceQuotes")){fields(quote,Set.of("sourceRef","quote"));String ref=quote.path("sourceRef").asText(),text=quote.path("quote").asText();if(!quote.path("quote").isTextual()||text.isBlank()||!s.facts().has(ref)||!node.path("sourceRefs").toString().contains("\""+ref+"\"")||!s.facts().path(ref).path("value").asText().contains(text))fail();if(ref.equals("N1"))noteQuote=true;
                    // Keep source offsets, not another stored copy of the customer's original words.
                    int start=s.facts().path(ref).path("value").asText().indexOf(text);((ObjectNode)quote).remove("quote");((ObjectNode)quote).put("start",start).put("end",start+text.length());}
                if(!noteQuote)fail();
            }else{
                fields(node,Set.of("items"));if(!node.path("items").isArray()||node.path("items").isEmpty()||node.path("items").size()>3)fail();
                for(var item:node.path("items")){fields(item,Set.of("factText","suggestion","sourceRefs"));sentence(item.path("factText"),item.path("sourceRefs"),s);String suggestion=item.path("suggestion").asText();if(!item.path("suggestion").isTextual()||suggestion.length()>100||!suggestion.matches("(可考虑|建议|方便时).*")||Pattern.compile("[0-9一二三四五六七八九十百千万亿]").matcher(suggestion).find())fail();unsafe(suggestion);}
            }
            return node;
        }catch(TextOrganizer.Failure e){throw e;}catch(Exception e){throw new TextOrganizer.Failure("INVALID_OUTPUT");}
    }
    private void sentence(JsonNode textNode,JsonNode refs,SummarySource.Snapshot s){
        if(!textNode.isTextual()||textNode.asText().isBlank()||textNode.asText().length()>600||!refs.isArray()||refs.isEmpty()||refs.size()>12)fail();
        Set<String> allowed=new HashSet<>();for(var ref:refs){if(!ref.isTextual()||!s.facts().has(ref.asText())||!allowed.add(ref.asText()))fail();}
        String text=textNode.asText();Matcher match=TOKEN.matcher(text);Set<String> used=new HashSet<>();while(match.find()){if(!allowed.contains(match.group(1)))fail();used.add(match.group(1));}
        if(used.isEmpty()||!used.equals(allowed))fail();String rest=TOKEN.matcher(text).replaceAll("");
        if(Pattern.compile("[0-9一二三四五六七八九十百千万亿{}]").matcher(rest).find())fail();unsafe(rest);
        String note=s.facts().path("N1").path("value").asText();if(s.kind().equals("PATIENT_NOTE")&&!note.isBlank()&&rest.contains(note))fail();
    }
    private void unsafe(String text){if(text.matches("(?s).*(https?://|<|>|已付款|已消费|从未|已联系|已决定|已到诊|自动|转账|发放|扣减|取消预约|修改预约|治疗方案).*"))fail();}
    private void fields(JsonNode n,Set<String> expected){if(!n.isObject()||n.size()!=expected.size())fail();n.fieldNames().forEachRemaining(k->{if(!expected.contains(k))fail();});}
    private static void fail(){throw new TextOrganizer.Failure("INVALID_OUTPUT");}
    public JsonNode render(JsonNode result,SummarySource.Snapshot s){
        var copy=result.deepCopy();if(s.kind().equals("PATIENT_NOTE")){((ObjectNode)copy).put("summary",replace(copy.path("summary").asText(),s));
            for(var quote:copy.path("evidenceQuotes")){String value=s.facts().path(quote.path("sourceRef").asText()).path("value").asText();((ObjectNode)quote).put("quote",value.substring(quote.path("start").asInt(),quote.path("end").asInt()));((ObjectNode)quote).remove(List.of("start","end"));}attach((ObjectNode)copy,s);
        }else for(var item:copy.path("items")){((ObjectNode)item).put("factText",replace(item.path("factText").asText(),s));attach((ObjectNode)item,s);}return copy;
    }
    private String replace(String text,SummarySource.Snapshot s){
        Matcher m=TOKEN.matcher(text);var out=new StringBuilder();int cursor=0;
        while(m.find()){appendLiteral(out,text.substring(cursor,m.start()));out.append(s.facts().path(m.group(1)).path("value").asText());cursor=m.end();}
        appendLiteral(out,text.substring(cursor));return out.toString();
    }
    private void appendLiteral(StringBuilder out,String literal){
        // Drop only the model's joining separator; never rewrite punctuation inside original words.
        if(!out.isEmpty()&&!literal.isEmpty()&&"。！？.!?".indexOf(out.charAt(out.length()-1))>=0&&"。，,；;".indexOf(literal.charAt(0))>=0)literal=literal.substring(1);
        out.append(literal);
    }
    private void attach(ObjectNode item,SummarySource.Snapshot s){var sources=json.createArrayNode();for(var ref:item.path("sourceRefs"))sources.add(s.references().path(ref.asText()));item.set("sources",sources);}
}
