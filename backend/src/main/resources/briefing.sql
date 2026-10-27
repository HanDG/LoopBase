WITH input AS MATERIALIZED (
  SELECT ?::bigint tenant, ?::date first_day, ?::date last_day, clock_timestamp() at
), p AS MATERIALIZED (
  SELECT p.* FROM clinic_patient p,input i WHERE tenant_id=i.tenant
), edges AS (
  SELECT a.id root,c.id child,'direct' level,c.referral_date FROM p a JOIN p c ON c.referrer_id=a.id WHERE c.id<>a.id
  UNION ALL
  SELECT a.id,c.id,'indirect',c.referral_date FROM p a JOIN p b ON b.referrer_id=a.id JOIN p c ON c.referrer_id=b.id WHERE c.id<>a.id AND c.id<>b.id
), counts AS (
  SELECT root,count(DISTINCT child) FILTER(WHERE level='direct') direct_count,
         count(DISTINCT child) FILTER(WHERE level='indirect') indirect_count
  FROM edges,input i WHERE i.first_day IS NULL OR referral_date BETWEEN i.first_day AND i.last_day GROUP BY root
), contacts AS (
  SELECT DISTINCT patient_id FROM patient_history h,input i WHERE h.tenant_id=i.tenant AND action IN ('CONTACT','CONTACT_PROCESS')
), entries AS (
  SELECT e.kind,e.delta,o.source_snapshot FROM point_entry e JOIN point_operation o ON o.id=e.operation_id AND o.tenant_id=e.tenant_id,input i WHERE e.tenant_id=i.tenant
), points AS (
 SELECT jsonb_build_object(
   'reward',coalesce(sum(delta::numeric) FILTER(WHERE kind='REWARD'),0)::text,
   'added',coalesce(sum(delta::numeric) FILTER(WHERE kind='ADD' AND NOT coalesce((source_snapshot->>'historicalOutstanding')::boolean,false)),0)::text,
   'historicalOutstanding',coalesce(sum(delta::numeric) FILTER(WHERE kind='ADD' AND coalesce((source_snapshot->>'historicalOutstanding')::boolean,false)),0)::text,
   'deducted',coalesce(-sum(delta::numeric) FILTER(WHERE kind='DEDUCT'),0)::text,
   'redeemed',(SELECT coalesce(sum(actual_points::numeric),0)::text FROM point_redemption r,input i WHERE r.tenant_id=i.tenant),
   'balance',(SELECT coalesce(sum(balance::numeric),0)::text FROM point_account a,input i WHERE a.tenant_id=i.tenant)
 ) value FROM entries
), requests AS (
 SELECT r.id,r.patient_id,p.name,r.preferred_method,r.created_at,
        (r.requested_points-r.redeemed_points) remaining,a.balance
 FROM point_exchange_request r JOIN p ON p.id=r.patient_id JOIN point_account a ON a.id=r.account_id AND a.tenant_id=r.tenant_id,input i WHERE r.tenant_id=i.tenant AND r.status='OPEN'
), appointments AS (
 SELECT a.*,p.name FROM clinic_appointment a JOIN p ON p.id=a.patient_id,input i
 WHERE a.tenant_id=i.tenant AND (starts_at AT TIME ZONE 'Asia/Shanghai')::date=(i.at AT TIME ZONE 'Asia/Shanghai')::date
), changes AS (
 SELECT o.*,p.name FROM appointment_operation o JOIN p ON p.id=o.patient_id,input i
 WHERE o.tenant_id=i.tenant AND o.action IN ('RESCHEDULE','CANCEL')
   AND (o.recorded_at AT TIME ZONE 'Asia/Shanghai')::date=(i.at AT TIME ZONE 'Asia/Shanghai')::date
   AND ((o.before_data->>'date')::date=(i.at AT TIME ZONE 'Asia/Shanghai')::date OR (o.result->>'date')::date=(i.at AT TIME ZONE 'Asia/Shanghai')::date)
)
SELECT jsonb_build_object(
 'generatedAt',i.at::text,'today',(i.at AT TIME ZONE 'Asia/Shanghai')::date::text,
 'allowBriefing',coalesce(s.allow_dentist_view_briefing,false),'allowPoints',coalesce(s.allow_dentist_view_points,false),
 'fingerprint',(SELECT md5(coalesce(string_agg(concat_ws(':',id,referrer_id,referral_date),',' ORDER BY id),'')) FROM p),
 'missingReferralDates',(SELECT count(*)::text FROM p WHERE referrer_id IS NOT NULL AND referral_date IS NULL),
 'patients',coalesce((SELECT jsonb_agg(jsonb_build_object('id',p.id::text,'name',p.name,'referrerId',p.referrer_id::text,'referralDate',p.referral_date::text,
     'directCount',coalesce(c.direct_count,0)::text,'indirectCount',coalesce(c.indirect_count,0)::text,
     'contactDate',p.contact_date::text,'contactVersion',p.contact_version::text,
     'contactText',CASE WHEN p.contact_date IS NOT NULL THEN '下次联系 '||p.contact_date::text WHEN h.patient_id IS NOT NULL THEN '已有联系记录，当前无待处理约定' WHEN nullif(btrim(p.note),'') IS NOT NULL THEN '已有情况备注，当前无待处理约定' ELSE '尚未记录联系情况' END) ORDER BY p.id)
   FROM p LEFT JOIN counts c ON c.root=p.id LEFT JOIN contacts h ON h.patient_id=p.id),'[]'::jsonb),
 'edges',coalesce((SELECT jsonb_agg(jsonb_build_object('root',root::text,'child',child::text,'level',level,'referralDate',referral_date::text)) FROM edges,input i WHERE i.first_day IS NULL OR referral_date BETWEEN i.first_day AND i.last_day),'[]'::jsonb),
 'points',(SELECT value FROM points),
 'requests',coalesce((SELECT jsonb_agg(jsonb_build_object('id',id::text,'patientId',patient_id::text,'name',name,'remaining',remaining::text,'balance',balance::text,'insufficient',balance<remaining,'method',preferred_method) ORDER BY created_at,id) FROM requests),'[]'::jsonb),
 'appointments',coalesce((SELECT jsonb_agg(jsonb_build_object('id',id::text,'patientId',patient_id::text,'name',name,'time',to_char(starts_at AT TIME ZONE 'Asia/Shanghai','HH24:MI'),'durationMinutes',duration_minutes::text,'state',status) ORDER BY starts_at,id) FROM appointments),'[]'::jsonb),
 'changes',coalesce((SELECT jsonb_agg(jsonb_build_object('id',id::text,'appointmentId',appointment_id::text,'patientId',patient_id::text,'name',name,'action',action,'before',before_data,'after',result,'recordedAt',recorded_at::text) ORDER BY id DESC) FROM changes),'[]'::jsonb)
)::text FROM input i LEFT JOIN clinic_point_setting s ON s.tenant_id=i.tenant;
