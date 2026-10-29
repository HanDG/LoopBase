"""Compare restored constraints, canonicalizing source CHECK SQL with PostgreSQL's own parser.
Only transaction-local empty TEMP tables in the quarantined restore DB are created; all roll back.
"""
import json,re,subprocess
from pathlib import Path
source='loopbase_wp71_20261029';restored='loopbase_wp71_restore_business3'
def query(database,statement):
 return subprocess.check_output(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d',database,'-qAt'],input=statement,universal_newlines=True)
statement="""BEGIN READ ONLY;
SELECT jsonb_agg(jsonb_build_object('table',r.relname,'name',c.conname,'type',c.contype::text,
'validated',c.convalidated,'deferred',c.condeferred,'deferrable',c.condeferrable,
'columns',c.conkey::text,'foreignColumns',c.confkey::text,'references',fr.relname,
'update',c.confupdtype::text,'delete',c.confdeltype::text,'match',c.confmatchtype::text,
'definition',pg_get_constraintdef(c.oid)) ORDER BY r.relname,c.conname)
FROM pg_constraint c JOIN pg_class r ON r.oid=c.conrelid LEFT JOIN pg_class fr ON fr.oid=c.confrelid
WHERE c.connamespace='public'::regnamespace;
ROLLBACK;"""
a=json.loads(query(source,statement));b=json.loads(query(restored,statement))
assert len(a)==len(b)==261
def key(row):return row['table']+':'+row['name']
target={key(row):row for row in b};canonical={};commands=['BEGIN;']
checks=[];different=[]
for row in a:
 other=target[key(row)]
 assert {k:v for k,v in row.items() if k!='definition'}=={k:v for k,v in other.items() if k!='definition'}
 if row['type']!='c':assert row['definition']==other['definition'];continue
 if row['definition']!=other['definition']:different.append(key(row))
 assert re.fullmatch('[a-z][a-z0-9_]*',row['table'])
 name='wp71_constraint_probe_'+str(len(checks));checks.append(row)
 commands+=['CREATE TEMP TABLE "'+name+'" (LIKE public."'+row['table']+'");',
 'ALTER TABLE pg_temp."'+name+'" ADD CONSTRAINT probe_check '+row['definition']+';',
 "SELECT jsonb_build_object('key','"+key(row).replace("'","''")+"','definition',pg_get_constraintdef(oid)) FROM pg_constraint WHERE conrelid='pg_temp."+name+"'::regclass AND conname='probe_check';"]
commands.append('ROLLBACK;')
for line in query(restored,'\n'.join(commands)).splitlines():
 record=json.loads(line);canonical[record['key']]=record['definition']
assert len(canonical)==len(checks)
for row in checks:assert canonical[key(row)]==target[key(row)]['definition'],key(row)
result={'constraints':len(a),'checkConstraintsParsedThroughPostgres':len(checks),'rawCheckDefinitionsDiffer':len(different),
'allMetadataAndNonCheckDefinitionsEqual':True,'allReparsedCheckDefinitionsEqual':True,
'persistentSourceAndRestoredObjectsModified':False,'temporaryEmptyTablesRolledBack':True}
(Path(__file__).parent/'fix-constraint-audit.json').write_text(json.dumps(result,indent=2))
print(json.dumps(result,indent=2))
