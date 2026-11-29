"""Build a test-only probe against an explicitly marked disposable server's libraries."""
from pathlib import Path
import os, subprocess, sys
root=Path(__file__).resolve().parent.parent
server=Path(sys.argv[1]).resolve(); java=Path(os.environ['JAVA_HOME'])/'bin'
assert (server/'.polder-disposable-test').is_file()
assert 'server-ip=127.0.0.1' in (server/'server.properties').read_text()
assert 'server-port=25582' in (server/'server.properties').read_text()
output=root/'polder-core/target/paper26-probe';output.mkdir(parents=True,exist_ok=True)
api=list(Path.home().glob('.m2/repository/io/papermc/paper/paper-api/26.3.build.237-stable/*.jar'));assert len(api)==1
jars=api+[root/'polder-core/target/PolderCore.jar']+list(server.glob('plugins/world*.jar'))+list(server.glob('libraries/**/*.jar'))
subprocess.run([str(java/'javac'),'--release','25','-cp',os.pathsep.join(map(str,jars)),'-d',str(output),str(root/'polder-core/src/integration/java/nl/poldersmp/core/Paper26Probe.java')],check=True)
(output/'plugin.yml').write_text("name: Paper26Probe\nversion: 1\nmain: nl.poldersmp.core.Paper26Probe\napi-version: '26.3'\ndepend: [PolderCore, PolderCinematics, PolderLobby, WorldGuard]\n")
subprocess.run([str(java/'jar'),'--create','--file',str(output.parent/'Paper26Probe.jar'),'-C',str(output),'.'],check=True)
print(output.parent/'Paper26Probe.jar')
