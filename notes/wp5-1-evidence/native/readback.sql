DO $$ BEGIN
  IF current_database()<>'loopbase_wp51_20261022' THEN RAISE EXCEPTION 'Wrong isolated database'; END IF;
END $$;
SELECT jsonb_pretty(jsonb_build_object(
  'database',current_database(),
  'patientCount',(SELECT count(*) FROM clinic_patient),
  'accounts',(SELECT jsonb_agg(jsonb_build_object('patientId',p.id,'name',p.name,'balance',a.balance::text) ORDER BY p.id)
    FROM point_account a JOIN clinic_patient p ON p.id=a.patient_id AND p.tenant_id=a.tenant_id),
  'rewardCount',(SELECT count(*) FROM point_operation WHERE kind='REWARD'),
  'adjustmentCount',(SELECT count(*) FROM point_operation WHERE kind IN ('ADD','DEDUCT')),
  'settingCount',(SELECT count(*) FROM point_operation WHERE kind='SETTING'),
  'entryCount',(SELECT count(*) FROM point_entry),
  'duplicateSourceRewardCount',(SELECT count(*) FROM point_operation WHERE consumer_patient_id=7 AND kind='REWARD'),
  'setting',(SELECT allow_dentist_view_points FROM clinic_point_setting WHERE tenant_id=1),
  'conservationViolations',(SELECT count(*) FROM point_account a WHERE a.balance<>(SELECT COALESCE(sum(e.delta),0) FROM point_entry e WHERE e.tenant_id=a.tenant_id AND e.patient_id=a.patient_id)),
  'delayTriggerCount',(SELECT count(*) FROM pg_trigger WHERE tgname='wp51_native_delay'),
  'delayFunctionCount',(SELECT count(*) FROM pg_proc WHERE proname='wp51_native_delay_reward'),
  'entries',(SELECT jsonb_agg(jsonb_build_object('id',e.id,'patientId',e.patient_id,'delta',e.delta::text,'before',e.balance_before::text,'after',e.balance_after::text,'originalRewardEntryId',e.original_reward_entry_id,'operationId',o.id,'kind',o.kind,'actorId',o.actor_id,'actorRole',o.actor_role,'recordedAt',o.recorded_at,'source',o.source_snapshot) ORDER BY e.id) FROM point_entry e JOIN point_operation o ON o.id=e.operation_id AND o.tenant_id=e.tenant_id)
));
