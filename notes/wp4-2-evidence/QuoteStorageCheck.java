import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.briefing.*;
public class QuoteStorageCheck {
 public static void main(String[] args) throws Exception {
  var json=new ObjectMapper();var facts=json.createObjectNode();facts.set("N1",json.createObjectNode().put("value","未接通，还未决定"));
  var source=new SummarySource.Snapshot(1,1,"OWNER","PATIENT_NOTE",1L,TextOrganizer.Origin.SYNTHETIC_FIXTURE,facts,json.createObjectNode(),"hash","date","day");
  var output=new SummaryOutput(json);var saved=output.validate("{\"summary\":\"原话提到{{N1}}。\",\"sourceRefs\":[\"N1\"],\"evidenceQuotes\":[{\"sourceRef\":\"N1\",\"quote\":\"未接通，还未决定\"}]}",source);
  if(saved.toString().contains("未接通，还未决定"))throw new AssertionError("Stored derived JSON duplicates the original note");
  if(!output.render(saved,source).path("evidenceQuotes").get(0).path("quote").asText().equals("未接通，还未决定"))throw new AssertionError("Original quote must remain inspectable");
  System.out.println("PASS stored quote offsets only; exact quote reconstructed from current protected source.");
 }
}
