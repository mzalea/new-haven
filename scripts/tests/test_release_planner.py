"""Fail-closed classification and evidence invalidation across real historical cases."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'scripts/release'))
from plan import classify, eligible, inventory, read, configured
from evidence import compatibility, proof_matches, reusable


class PlannerTests(unittest.TestCase):
    def plan(self, changes, baseline=None):
        baseline = baseline or {'pack/datapacks/demo/pack.mcmeta':'old'}
        current = dict(baseline)
        current.update({p:'new' for p in changes})
        return classify(current, baseline, lambda p:(b'{}',changes[p]), {'demo'})

    def test_declarative_allowlist(self):
        for kind in ('recipes','loot_tables','tags/items','tags/blocks','predicates','advancements'):
            self.assertEqual(self.plan({f'pack/datapacks/demo/data/test/{kind}/x.json':b'{}'})['action'],'reload')

    def test_unsafe_new_unknown_and_rewarded_data_require_review(self):
        for path, data in [('pack/datapacks/demo/data/test/functions/a.mcfunction',b'say x'),
                           ('pack/datapacks/demo/data/test/worldgen/biome/a.json',b'{}'),
                           ('pack/datapacks/demo/data/test/tags/worldgen/biome/a.json',b'{}'),
                           ('pack/datapacks/new/data/test/recipes/a.json',b'{}'),
                           ('pack/datapacks/demo/data/test/advancements/a.json',b'{"rewards":{"experience":1}}'),
                           ('pack/datapacks/demo/data/test/recipes/a.json',b'broken'),
                           ('scripts/deploy/x.sh',b'')]:
            with self.subTest(path=path): self.assertEqual(self.plan({path:data})['action'],'restart-manual')

    def test_pending_java_cannot_hide_behind_later_recipe(self):
        changes={'mods/newhaven-core/src/X.java':b'class X {}','pack/datapacks/demo/data/test/recipes/a.json':b'{}'}
        self.assertFalse(self.plan(changes)['automatic'])

    def test_beta_has_no_bot_service_but_production_must_review_mixed_changes(self):
        recipe='pack/datapacks/demo/data/test/recipe/a.json'
        bot='server/discord-bot/src/x.ts'
        before={'pack/datapacks/demo/pack.mcmeta':'old',bot:'old'}
        after={**before,recipe:'new',bot:'new'}
        content=lambda p:(None if p not in before else b'{}',b'{}')
        self.assertEqual(classify(after,before,content,{'demo'},'beta')['action'],'reload')
        self.assertEqual(classify(after,before,content,{'demo'},'prod')['action'],'restart-manual')

    def test_nonshipping_and_isolated_components(self):
        for path,action in [('docs/test.md','checks-only'),('client/config/x','client-manual'),('server/discord-bot/src/x.ts','bot-manual')]:
            self.assertEqual(self.plan({path:b'{}'})['action'],action)

    def test_metadata_description_only(self):
        path='pack/datapacks/demo/pack.mcmeta'
        a=b'{"pack":{"pack_format":48,"description":"old"}}'
        b=b'{"pack":{"pack_format":48,"description":"new"}}'
        self.assertTrue(eligible(path,a,b,{'demo'},{path:'x'}))
        self.assertFalse(eligible(path,a,b.replace(b'48',b'49'),{'demo'},{path:'x'}))

    def test_historical_changes(self):
        for sha,action in [('c5c9f45','reload'),('51d5bc7','reload'),('9e531c1','restart-manual'),('17643e4','restart-manual'),('399fc3b','restart-manual')]:
            with self.subTest(sha=sha):
                before=inventory(ROOT,sha+'^'); after=inventory(ROOT,sha)
                result=classify(after,before,lambda p:(read(ROOT,p,sha+'^') if p in before else None,read(ROOT,p,sha) if p in after else None),configured(ROOT,sha+'^') & configured(ROOT,sha))
                self.assertEqual(result['action'],action)


class EvidenceTests(unittest.TestCase):
    def test_corrupt_missing_or_failed_evidence_is_not_reusable(self):
        import hashlib
        with tempfile.TemporaryDirectory() as directory:
            jar=Path(directory)/'mod.jar';jar.write_bytes(b'jar')
            entry=dict(input_sha256='input',jar_sha256=hashlib.sha256(b'jar').hexdigest(),build='passed',gametest='passed')
            self.assertTrue(reusable(entry,'input',jar,True))
            self.assertFalse(reusable(entry,'changed',jar,True))
            self.assertFalse(reusable({**entry,'gametest':'failed'},'input',jar,True))
            jar.write_bytes(b'corrupt');self.assertFalse(reusable(entry,'input',jar,True))
            jar.unlink();self.assertFalse(reusable(entry,'input',jar,True))

    def test_compatibility_requires_digest_and_every_input_matches(self):
        args=['server','client','loader','image@sha256:'+'a'*64,'verifier']
        key=compatibility(*args)
        proof=dict(schema=1,client_join='passed',compatibility_key=key,trusted_main_run='123')
        self.assertTrue(proof_matches(proof,key))
        for i in (0,1,2,4):
            changed=args.copy();changed[i]+='changed'
            self.assertFalse(proof_matches(proof,compatibility(*changed)))
        with self.assertRaises(ValueError): compatibility('s','c','l','image:latest','v')
