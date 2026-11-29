"""Build a test-only visual lifecycle probe for the marked disposable Paper26 server."""
from pathlib import Path
import os, subprocess, sys
root=Path(__file__).resolve().parent.parent
server=Path(sys.argv[1]).resolve(); java=Path(os.environ['JAVA_HOME'])/'bin'
assert (server/'.polder-disposable-test').is_file()
assert 'server-ip=127.0.0.1' in (server/'server.properties').read_text()
assert 'server-port=25582' in (server/'server.properties').read_text()
output=root/'polder-cinematics/target/visual-probe';output.mkdir(parents=True,exist_ok=True)
api=list(Path.home().glob('.m2/repository/io/papermc/paper/paper-api/26.3.build.237-stable/*.jar'));assert len(api)==1
jars=api+list(server.glob('libraries/**/*.jar'))
subprocess.run([str(java/'javac'),'--release','25','-cp',os.pathsep.join(map(str,jars)),'-d',str(output),str(root/'polder-cinematics/src/integration/java/nl/poldersmp/cinematics/PackVisualProbe.java')],check=True)
(output/'plugin.yml').write_text("name: PackVisualProbe\nversion: 1\nmain: nl.poldersmp.cinematics.PackVisualProbe\napi-version: '26.3'\ndepend: [PolderCinematics]\ncommands:\n  packvisualprobe:\n    permission: op\n")
subprocess.run([str(java/'jar'),'--create','--file',str(output.parent/'PackVisualProbe.jar'),'-C',str(output),'.'],check=True)
print(output.parent/'PackVisualProbe.jar')
