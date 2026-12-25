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
(sleep 45; echo stop) | timeout 240 java -Xmx3G -jar paper.jar --nogui > first.log 2>&1; tail -5 first.log
CP=$(find libraries versions -name '*.jar' | tr '\n' ':')
mkdir -p cls && javac -cp "$CP" -d cls ../paper/src/CobbleCheck.java 2>&1 | sed 's/^/[RL-TEST] javac /' | head -20
[ -f cls/cc/CobbleCheck.class ] || { echo "[RL-TEST] ERR compile failed"; exit 1; }
cp ../paper/plugin.yml cls/ && (cd cls && jar cf ../plugins/cc.jar .)
cd ..; i=0
for r in VANILLA EIGENCRAFT ALTERNATE_CURRENT; do
  i=$((i+1)); cp -r srv s$i; rm -rf s$i/world s$i/world_*
  sed -i "s/redstone-implementation: .*/redstone-implementation: $r/" s$i/config/paper-world-defaults.yml
  echo "server-port=2560$i" >> s$i/server.properties
  (cd s$i && timeout 420 java -Xmx3G -Dcc.tag=$r -Dcc.build=$PWD/../paper/build.txt -jar paper.jar --nogui > run.log 2>&1) &
done
wait
for i in 1 2 3; do grep -E "RL-TEST|ERROR|Exception" s$i/run.log | head -40; tail -3 s$i/run.log; done
