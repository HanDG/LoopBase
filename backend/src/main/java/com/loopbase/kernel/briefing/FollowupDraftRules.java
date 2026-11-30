package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.regex.Pattern;

/** Local, conservative drafts; explicitly not a model response. No person or business action inference. */
public final class FollowupDraftRules {
    private FollowupDraftRules() { }
    public static ObjectNode draft(ObjectMapper json,String text,LocalDate today){
        var out=json.createObjectNode().put("title",text.substring(0,Math.min(120,text.length()))).put("note",text).putNull("dueDate").put("duePeriod","ANY").putNull("dueTime");var warnings=out.putArray("warnings");
        LocalDate date=null;boolean uncertain=false;
        var explicit=Pattern.compile("(?<![0-9])[0-9]{4}-[0-9]{2}-[0-9]{2}(?![0-9])").matcher(text);
        while(explicit.find()){try{var found=LocalDate.parse(explicit.group());if(found.getYear()<1)throw new IllegalArgumentException();if(date!=null&&!date.equals(found))uncertain=true;date=found;}catch(Exception e){uncertain=true;}}
        var week=Pattern.compile("(?<!下)下周([一二三四五六日天])").matcher(text);
        while(week.find()){int day="一二三四五六日天".indexOf(week.group(1))+1;if(day==8)day=7;var next=today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(day-1);if(date!=null&&!date.equals(next))uncertain=true;date=next;}
        if(text.contains("明天")||text.contains("后天")){var next=today.plusDays(text.contains("后天")?2:1);if(date!=null&&!date.equals(next)||text.contains("明天")&&text.contains("后天"))uncertain=true;date=next;}
        if(date!=null&&Pattern.compile("不是|不在|不要在|取消|改天|或者|还是").matcher(text).find())uncertain=true;
        boolean refusal=Pattern.compile("暂不联系|不要联系|不用联系|不希望.{0,4}联系|不想.{0,4}联系|停止联系").matcher(text).find();
        if(refusal){date=null;warnings.add("原话包含不希望联系的意愿，请先核对，不能自动安排联系。");}
        if(uncertain){date=null;warnings.add("日期无效或存在多个不同日期，请人工确定。");}
        if(date==null&&!refusal&&!uncertain)warnings.add("日期未明确，请人工选择；没有补造时间。");
        if(Pattern.compile("还没约|未预约|尚未预约|不要自动预约").matcher(text).find())warnings.add("原话不代表已建立预约，本草稿不会创建预约。");
        if(date!=null){out.put("dueDate",date.toString());String period="ANY";int count=0;for(String[] p:new String[][]{{"上午","MORNING"},{"下午","AFTERNOON"},{"晚上","EVENING"}})if(text.contains(p[0])){period=p[1];count++;}if(count==1)out.put("duePeriod",period);else if(count>1)warnings.add("出现多个时段，请人工确定。");
            var time=Pattern.compile("(?<![0-9])[0-2][0-9]:[0-5][0-9](?![0-9])").matcher(text);String exact=null;while(time.find()){try{LocalTime.parse(time.group());if(exact!=null&&!exact.equals(time.group())){warnings.add("存在多个精确时间，请人工核对。");exact=null;break;}exact=time.group();}catch(Exception e){warnings.add("精确时间无效，请核对。");}}if(exact!=null){out.put("dueTime",exact).put("duePeriod","ANY");}
            if(date.isBefore(today))warnings.add("日期早于今天，请核对是否为历史记录。");
        }
        warnings.add("请核对当前客户、事项和下一步，再确认保存。");return out;
    }
}
