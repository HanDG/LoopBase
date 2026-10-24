package com.loopbase.kernel.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.SessionMapper;
import com.loopbase.kernel.identity.service.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customer-only projection; never serializes an internal operation or source snapshot. */
@Service
public class MemberPointService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionMapper rows;
    private final SessionService sessions;
    private final MemberProofService proofs;
    private record Scope(long tenant,long patient) { }
    public MemberPointService(JdbcTemplate db,ObjectMapper json,SessionMapper rows,SessionService sessions,MemberProofService proofs) {
        this.db=db;this.json=json;this.rows=rows;this.sessions=sessions;this.proofs=proofs;
    }
    private MemberAccessException expired() {return new MemberAccessException(401,"会话已失效，请重新进入本人入口");}
    private Scope own(long source) {
        var row=rows.selectCurrentById(source);
        if(row==null)throw expired();
        if(row.getKind()!=SessionKind.TENANT || row.getRoleType()!=RoleType.MEMBER || row.getChannel()!=SessionChannel.MINIAPP || row.getRestricted())
            throw new MemberAccessException(403,"请从客户本人入口进入");
        proofs.lockMember(row);
        var s=sessions.validateById(source).orElseThrow(this::expired);
        barrier(source);
        var ids=db.queryForList("SELECT p.id FROM member_patient_link l JOIN clinic_patient p ON p.id=l.patient_id AND p.tenant_id=l.tenant_id "
                +"WHERE l.authorization_id=? AND l.identity_id=? AND l.tenant_id=? AND p.identity_id=?",Long.class,
                row.getAuthorizationId(),s.identityId(),s.tenantId(),s.identityId());
        if(ids.size()!=1)throw expired();
        return new Scope(s.tenantId(),ids.get(0));
    }
    private void barrier(long source) {
        if(db.queryForObject("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",Long.class,source)!=1)throw expired();
    }
    public static long positiveId(String value) {
        if(value==null || !value.matches("[1-9][0-9]{0,18}"))throw new MemberAccessException(400,"请核对记录编号");
        try{return Long.parseLong(value);}catch(NumberFormatException e){throw new MemberAccessException(400,"请核对记录编号");}
    }
    @Transactional
    public JsonNode summary(long source) {
        var scope=own(source);
        String balance=db.queryForObject("SELECT COALESCE((SELECT balance FROM point_account WHERE tenant_id=? AND patient_id=?),0)::text",String.class,scope.tenant(),scope.patient());
        String asOf=db.queryForObject("SELECT clock_timestamp()::text",String.class);
        var result=json.createObjectNode().put("balance",balance).put("asOf",asOf);
        barrier(source);return result;
    }
    @Transactional
    public JsonNode entries(long source,String beforeId,String kind) {
        var scope=own(source);
        long before=beforeId==null?Long.MAX_VALUE:positiveId(beforeId);
        String filter=kind==null?"ALL":kind;
        if(!Set.of("ALL","REWARD").contains(filter))throw new MemberAccessException(400,"请核对记录筛选");
        var items=read(scope," AND (? OR e.id<?) AND (?='ALL' OR e.kind='REWARD') ORDER BY e.id DESC LIMIT 51",beforeId==null,before,filter);
        boolean more=items.size()>50;var selected=items.subList(0,Math.min(50,items.size()));
        var result=json.createObjectNode();result.set("items",json.valueToTree(selected));result.put("hasMore",more);
        if(more)result.put("nextBeforeId",selected.get(selected.size()-1).path("id").asText());else result.putNull("nextBeforeId");
        barrier(source);return result;
    }
    @Transactional
    public JsonNode detail(long source,String id) {
        var scope=own(source);long entry=positiveId(id);
        var items=read(scope," AND e.id=?",entry);
        if(items.isEmpty())throw new MemberAccessException(404,"未找到本人的积分记录");
        barrier(source);return items.get(0);
    }
    private List<ObjectNode> read(Scope scope,String suffix,Object... extra) {
        var args=new ArrayList<Object>(List.of(scope.tenant(),scope.patient()));Collections.addAll(args,extra);
        // Only this boolean leaves source_snapshot; free text and other recipients never enter the DTO.
        return db.query("SELECT e.id,e.kind,e.level,e.delta,e.balance_before,e.balance_after,e.original_reward_entry_id,o.recorded_at,"
                +"(o.source_snapshot->'historicalOutstanding'='true'::jsonb) AS historical FROM point_entry e "
                +"JOIN point_operation o ON o.id=e.operation_id AND o.tenant_id=e.tenant_id "
                +"WHERE e.tenant_id=? AND e.patient_id=?"+suffix,(r,n)->{
                    String kind=r.getString("kind"),label;
                    String original=r.getString("original_reward_entry_id");
                    if(kind.equals("REWARD")) {
                        label=switch(r.getString("level")){case "DIRECT"->"推荐奖励";case "INDIRECT"->"推荐带来的额外奖励";
                            default->throw new MemberAccessException(503,"积分记录暂不可用，请稍后再试");};
                    } else if(kind.equals("REDEEM"))label="实际兑现";
                    else if(kind.equals("REDEEM_CORRECT"))label="兑现数量更正";
                    else if(kind.equals("ADD") && r.getBoolean("historical"))label="历史未兑现奖励补加";
                    else if(!Set.of("ADD","DEDUCT").contains(kind))throw new MemberAccessException(503,"积分记录暂不可用，请稍后再试");
                    else if(original!=null)label="奖励登记更正";
                    else label=kind.equals("ADD")?"Point 补加":"Point 扣减";
                    var out=json.createObjectNode().put("id",r.getString("id")).put("kind",kind).put("label",label)
                            .put("delta",r.getString("delta")).put("balanceBefore",r.getString("balance_before"))
                            .put("balanceAfter",r.getString("balance_after")).put("recordedAt",r.getString("recorded_at"));
                    if(original==null)out.putNull("originalEntryId");else out.put("originalEntryId",original);
                    return out;
                },args.toArray());
    }
}
