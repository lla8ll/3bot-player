# Credential-free resolved Maven graph audit; reports coordinates and advisory IDs only.
import collections
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import tarfile
import tempfile
import urllib.request
import time
import shutil

def emit(kind, **fields):
    print("SECURITY_AUDIT " + json.dumps({"kind": kind, **fields}, sort_keys=True), flush=True)

def run(args, cwd=None, timeout=600, ok=(0,)):
    result = subprocess.run(args, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, timeout=timeout, env={**os.environ, "GIT_TERMINAL_PROMPT":"0"})
    if result.returncode not in ok:
        # Never print arbitrary subprocess output; may contain a credential.
        if args[0] in ("gradle","bash"):
            for line in (result.stdout+"\n"+result.stderr).splitlines():
                if re.search(r"Minimum supported Gradle version|Could not find or load main class|No signature of method|Could not get unknown property|Unresolved security inventory configuration|No Maven dependencies resolved|Could not resolve all|SDK location not found|Unsupported class file major version",line):
                    print("GRADLE_DIAGNOSTIC "+re.sub(r"[^A-Za-z0-9 .:_()/-]","?",line)[:220],flush=True)
        raise RuntimeError(f"{args[0]} returned {result.returncode}")
    return result

def query_osv(coords, name, scope):
    coords=sorted(set(coords))
    assert coords, "empty resolved Maven graph"
    matches=[]
    def post(queries):
        payload=json.dumps({"queries":queries}).encode()
        req=urllib.request.Request("https://api.osv.dev/v1/querybatch",data=payload,headers={"Content-Type":"application/json"})
        for attempt in range(3):
            try:
                with urllib.request.urlopen(req,timeout=45) as response:
                    rows=json.load(response)["results"]
                assert len(rows)==len(queries)
                return rows
            except Exception:
                if attempt==2: raise
                time.sleep(2**attempt)
    for start in range(0,len(coords),100):
        group=coords[start:start+100]
        queries=[{"package":{"ecosystem":"Maven","name":g+":"+a},"version":v} for g,a,v in group]
        rows=post(queries)
        for c,q,r in zip(group,queries,rows):
            vulns=r.get("vulns",[])
            while r.get("next_page_token"):
                r=post([{**q,"page_token":r["next_page_token"]}])[0]
                vulns+=r.get("vulns",[])
            ids=sorted(set(x["id"] for x in vulns))
            if ids: matches.append({"coordinate":":".join(c),"advisories":ids})
    emit("maven-osv",repo=name,scope=scope,status="findings" if matches else "clean",coordinates=len(coords),issues=matches)

INIT = r"""
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
gradle.projectsEvaluated {
    rootProject.tasks.register('securityResolvedGraph') {
        doLast {
            def count = 0
            def scan = { cfg, scope ->
                def result = cfg.incoming.resolutionResult
                def bad = result.allDependencies.findAll { it instanceof UnresolvedDependencyResult }
                if (!bad.isEmpty()) throw new GradleException("Unresolved security inventory configuration " + cfg.name)
                result.allComponents.each { c ->
                    if (c.id instanceof ModuleComponentIdentifier) {
                        println("SECURITY_MAVEN " + scope + " " + c.id.group + ":" + c.id.module + ":" + c.id.version)
                        count++
                    }
                }
            }
            rootProject.allprojects.each { p ->
                def cp = p.buildscript.configurations.findByName('classpath')
                if(cp != null && cp.canBeResolved) scan(cp, 'build-classpath')
                p.configurations.findAll { c ->
                    c.canBeResolved && (c.name ==~ /(?i).*(runtimeclasspath|compileclasspath|annotationprocessorclasspath|ksp.*classpath)$/)
                }.each { c -> scan(c, c.name.equalsIgnoreCase('releaseRuntimeClasspath') ? 'release-runtime' : 'other-configurations') }
            }
            if (count == 0) throw new GradleException("No Maven dependencies resolved")
        }
    }
}
"""
def gradle_scan(path,name,root,scope):
    if os.environ.get("SECURITY_GUAVA_CANDIDATE")=="1":
        candidates=[path/"app"/"build.gradle.kts", path/"app"/"build.gradle"]
        app=next(f for f in candidates if f.is_file())
        app.write_text(app.read_text()+'\ndependencies { implementation("com.google.guava:guava:33.7.2-android") }\n')
        emit("guava-candidate",repo=name,version="33.7.2-android",unsigned=True)
    init=root/"security.init.gradle"
    init.write_text(INIT)
    wrapper=path/"gradlew"
    cmd=["gradle"]
    result=run(cmd+["--no-daemon","--console=plain","-I",str(init),"securityResolvedGraph"],path,timeout=600)
    groups=collections.defaultdict(list)
    for line in result.stdout.splitlines():
        if line.startswith("SECURITY_MAVEN "):
            group, coordinate=line[15:].strip().split(" ",1)
            p=coordinate.split(":")
            assert len(p)==3 and all(p), "invalid Maven coordinate"
            groups[group].append(tuple(p))
    assert groups.get("release-runtime"), "release-runtime inventory missing"
    for group,coords in sorted(groups.items()):
        query_osv(coords,name,scope+":"+group)
    if os.environ.get("SECURITY_GUAVA_CANDIDATE")=="1":
        selected=[v for g,a,v in groups["release-runtime"] if g=="com.google.guava" and a=="guava"]
        assert selected and set(selected)=={"33.7.2-android"}, "candidate not selected"
        run(["gradle","--no-daemon","--console=plain",":app:assembleRelease"],path,timeout=600)
        if name=="3bot-player": run(["gradle","--no-daemon","--console=plain",":app:testDebugUnitTest"],path,timeout=600)
        emit("candidate-build",repo=name,status="unsigned-build-success",selected=sorted(set(selected)))


with tempfile.TemporaryDirectory(prefix='player-audit-') as tmp:
    gradle_scan(pathlib.Path.cwd(),'3bot-player',pathlib.Path(tmp),'toolchain-candidate')
