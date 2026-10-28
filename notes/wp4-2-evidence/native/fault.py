"""Explicit final-write fault for the owned non-billing native fixture only."""
import subprocess,sys
assert len(sys.argv)==2 and sys.argv[1] in {'enable','disable'}
base=['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp42_20261028']
guard="DO $$ BEGIN IF current_database()<>'loopbase_wp42_20261028' THEN RAISE EXCEPTION 'wrong fixture'; END IF; END $$;"
disable='DROP TRIGGER IF EXISTS wp42_native_final_fail ON clinic_ai_interpretation; DROP FUNCTION IF EXISTS wp42_native_final_fail();'
enable="CREATE FUNCTION wp42_native_final_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'explicit native final-write fixture'; END $$; CREATE TRIGGER wp42_native_final_fail BEFORE UPDATE ON clinic_ai_interpretation FOR EACH ROW EXECUTE FUNCTION wp42_native_final_fail();"
sql='BEGIN;'+guard+disable+(enable if sys.argv[1]=='enable' else '')+'COMMIT;'
subprocess.run(base,input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
print('PASS owned native final-write fault',sys.argv[1],'; no changes to original business tables')
