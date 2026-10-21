/** Read-only adapter to the existing immutable-release runtime receipt. No deployment authority. */
import { createHash } from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { readFile, lstat, readdir, realpath } from 'node:fs/promises';
import { join, resolve, relative, isAbsolute } from 'node:path';

export interface RuntimeProofPaths {
  runtimePath: string; root: string;
  /** Trusted dependency injection for filesystem tests, never a request field. */
  inspect?: (container: string) => Promise<{image:string; healthy:boolean}>;
}
export async function verifyFeedbackRelease(proof: RuntimeProofPaths, env: 'beta'|'prod', revision: string, digest: string): Promise<unknown> {
  const root = await realpath(proof.root);
  const r = JSON.parse(await readFile(proof.runtimePath,'utf8'));
  const p = r.compatibility;
  if (r.schema !== 1 || r.source_sha !== revision || r.container !== (env === 'beta' ? 'new-haven-beta':'new-haven')
    || !p || p.schema !== 1 || p.client_join !== 'passed' || p.source_sha !== revision
    || p.release_sha256 !== digest || String(p.run_id) !== String(r.run_id)
    || !/^[1-9][0-9]*$/.test(String(p.trusted_main_run))
    || !/^[a-f0-9]{64}$/.test(p.compatibility_key ?? '') || !/^[a-f0-9]{64}$/.test(p.pack_sha256 ?? '')
    || (r.pack_sha256 !== undefined && p.pack_sha256 !== r.pack_sha256))
    throw new Error('Release proof does not match revision/environment/artifact');
  for (const name of [env === 'beta' ? 'server/beta/data' : 'server/data', '']) {
    for (const flag of ['.newhaven-handoff-failure.json','.newhaven-reload-blocked']) {
      try { await lstat(join(root,name,flag)); } catch (e) { if ((e as NodeJS.ErrnoException).code === 'ENOENT') continue; throw e; }
      throw new Error('Deployment quarantined');
    }
  }
  if (!Array.isArray(r.observed_paths) || !r.observed_paths.length || !r.observed || typeof r.observed !== 'object')
    throw new Error('Missing observed runtime evidence');
  const actual: Record<string,string> = {};
  const walk = async (name: string): Promise<void> => {
    if (typeof name !== 'string' || !name || isAbsolute(name) || name.split(/[\\/]/).includes('..')) throw new Error('Unsafe observed path');
    const path = resolve(root,name);
    if (relative(root,path).startsWith('..')) throw new Error('Unsafe observed path');
    // Reject symlinks in ancestors as well as leaves.
    let parent = root;
    for (const part of name.split('/')) {
      parent = join(parent,part);
      if ((await lstat(parent)).isSymbolicLink()) throw new Error('Symlinked runtime evidence');
    }
    const stat = await lstat(path);
    if (stat.isDirectory()) { for (const child of await readdir(path)) await walk(`${name}/${child}`); }
    else if (stat.isFile()) actual[name] = createHash('sha256').update(await readFile(path)).digest('hex');
    else throw new Error('Unsupported runtime file');
  };
  for (const name of r.observed_paths) await walk(name);
  const keys = Object.keys(actual).sort();
  if (JSON.stringify(keys) !== JSON.stringify(Object.keys(r.observed).sort()) || keys.some(k => actual[k] !== r.observed[k]))
    throw new Error('Observed runtime digest mismatch');
  const inspect = proof.inspect ?? (async (container: string) => {
    const {stdout} = await promisify(execFile)('docker',['inspect','--format','{{json .}}',container],{timeout:15000,maxBuffer:1024*1024});
    const c = JSON.parse(stdout); return {image:c.Image as string,healthy:c.State?.Running === true && c.State?.Health?.Status === 'healthy'};
  });
  const container = await inspect(r.container);
  if (!container.healthy || container.image !== r.image_id) throw new Error('Runtime image/health does not match proof');
  return {sourceSha:revision,releaseSha256:digest,runId:r.run_id,packSha256:p.pack_sha256,observedAt:Date.now()};
}
