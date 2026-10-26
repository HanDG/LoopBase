"""Move only the isolated test reminder clock to an existing task's due time; never edit business facts."""
import argparse,json,subprocess
from pathlib import Path
parser=argparse.ArgumentParser()
parser.add_argument('appointment',type=int)
parser.add_argument('--version',type=int)
parser.add_argument('--offset-seconds',type=int,default=0)
args=parser.parse_args()
assert args.appointment>0 and -1<=args.offset_seconds<=5
where=f'appointment_id={args.appointment}'
if args.version is not None:
    assert args.version>0
    where+=f' AND appointment_version={args.version}'
query=f"SELECT to_char((due_at+interval '{args.offset_seconds} seconds') AT TIME ZONE 'UTC','YYYY-MM-DD\"T\"HH24:MI:SS.US\"Z\"') FROM appointment_reminder WHERE {where} ORDER BY id DESC LIMIT 1"
value=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp62_20261026','-Atc',query],text=True).strip()
assert value.endswith('Z') and len(value)>20,value
Path('/tmp/loopbase-wp62-reminder-time').write_text(value)
print(json.dumps({'testOnlyReminderNow':value,'appointment':str(args.appointment),'version':args.version,'businessTablesModified':False,'authClockModified':False}))
