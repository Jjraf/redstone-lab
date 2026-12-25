set -x
UA="cobble-check/1.0 (https://github.com/Jjraf/redstone-lab)"
mkdir -p srv/plugins && cd srv
curl -s -A "$UA" https://fill.papermc.io/v3/projects/paper/versions/26.3/builds > b.json
python3 - <<'P'
import json;b=json.load(open('b.json'));print('[RL-TEST] builds',len(b) if isinstance(b,list) else b);x=b[0];print('[RL-TEST] build',x['id'],x['channel']);open('url','w').write(x['downloads']['server:default']['url'])
P
curl -sL -A "$UA" "$(cat url)" -o paper.jar; ls -la paper.jar
echo eula=true > eula.txt
printf 'online-mode=false\nlevel-type=minecraft\\:flat\npause-when-empty-seconds=-1\nspawn-protection=0\nview-distance=6\nsimulation-distance=6\nmax-tick-time=-1\nspawn-monsters=false\n' > server.properties
(sleep 60; echo stop) | timeout 240 java -Xmx3G -jar paper.jar --nogui > first.log 2>&1; tail -5 first.log
CP=$(find libraries -name '*.jar' | tr '\n' ':')
mkdir -p cls && javac -cp "$CP" -d cls ../paper/src/CobbleCheck.java 2>&1 | sed 's/^/[RL-TEST] javac /' | head -20
cp ../paper/plugin.yml cls/ && (cd cls && jar cf ../plugins/cc.jar .)
grep -n "redstone-implementation" config/paper-world-defaults.yml | sed 's/^/[RL-TEST] cfg /'
for r in VANILLA EIGENCRAFT ALTERNATE_CURRENT; do
  sed -i "s/redstone-implementation: .*/redstone-implementation: $r/" config/paper-world-defaults.yml
  rm -rf world world_*; timeout 700 java -Xmx3G -Dcc.tag=$r -Dcc.build=$PWD/../paper/build.txt -jar paper.jar --nogui > run.log 2>&1
  grep -E "RL-TEST|ERROR|Exception" run.log | head -40
  grep -h -A12 "$r" world/paper-world.yml 2>/dev/null | head -3
done
