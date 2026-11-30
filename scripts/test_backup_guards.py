"""CLI guard tests; subprocesses are fakes here. The recovery drill uses real PG separately."""
import contextlib
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('loopbase_backup', Path(__file__).with_name('loopbase-backup.py'))
backup = importlib.util.module_from_spec(spec)
spec.loader.exec_module(backup)


class BackupGuards(unittest.TestCase):
    source = 'a' * 64
    target = 'b' * 64

    def setUp(self):
        self.folder = tempfile.TemporaryDirectory(prefix='loopbase-wp71-')
        self.addCleanup(self.folder.cleanup)
        self.file = Path(self.folder.name) / 'backup.dump'
        self.file.write_bytes(b'fictional guard fixture')
        self.file.with_suffix('.json').write_text(json.dumps({'database':'loopbase_source','containerId':self.source,'sha256':hashlib.sha256(self.file.read_bytes()).hexdigest(),'bytes':self.file.stat().st_size,'toolVersion':'fixture'}))

    def invoke(self, flags=(), inspected=None, exists=False, target_name='loopbase_restore_guard'):
        def output(command, **kwargs):
            if command[:2] == ['docker','inspect']:
                return json.dumps({'id':inspected or self.target,'project':'loopbase'})
            if command[0:2] == ['docker','exec'] and 'psql' in command:
                return target_name if exists else ''
            raise AssertionError('Unexpected subprocess')
        args=['loopbase-backup.py','restore','--database',target_name,'--backup',str(self.file),'--container','new-target',*flags]
        with patch('sys.argv',args), patch.object(backup.subprocess,'check_output',side_effect=output), patch.object(backup.subprocess,'run') as run, contextlib.redirect_stdout(io.StringIO()):
            try:
                backup.main()
            except BaseException:
                self.assertFalse(run.called,'A refused restore must not create or restore any database')
                raise
            return run.call_args_list

    def explicit(self):
        return ['--expected-source-container-id',self.source,'--expected-target-container-id',self.target]

    def test_another_target_requires_both_exact_identities(self):
        for flags in [[],['--expected-source-container-id',self.source],['--expected-target-container-id',self.target]]:
            with self.subTest(flags=flags), self.assertRaises(ValueError):
                self.invoke(flags)

    def test_explicit_new_target_restores_only_to_new_database(self):
        calls=self.invoke(self.explicit())
        self.assertEqual(2,len(calls))
        for call in calls:
            self.assertEqual(self.target,call.args[0][2 if call.args[0][2]!='-i' else 3])
            self.assertIn('loopbase_restore_guard',call.args[0])
        self.assertIn('createdb',calls[0].args[0])
        self.assertIn('pg_restore',calls[1].args[0])

    def test_wrong_source_or_target_is_refused(self):
        for flags in [['--expected-source-container-id','c'*64,'--expected-target-container-id',self.target],['--expected-source-container-id',self.source,'--expected-target-container-id','c'*64]]:
            with self.subTest(flags=flags), self.assertRaises(ValueError):
                self.invoke(flags)

    def test_existing_target_and_corrupted_dump_are_refused(self):
        with self.assertRaises(ValueError):self.invoke(self.explicit(),exists=True)
        self.file.write_bytes(b'corrupted')
        with self.assertRaises(ValueError):self.invoke(self.explicit())

    def test_original_container_restore_is_backward_compatible(self):
        self.assertEqual(2,len(self.invoke(inspected=self.source,target_name='loopbase_wp71_restore_guard')))


if __name__ == '__main__':
    unittest.main()
