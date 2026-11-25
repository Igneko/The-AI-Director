#!/usr/bin/env bash
# Sonidos originales de la cinemática "Last Stand" (sintetizados con ffmpeg, sin muestras externas).
# Uso: bash tools/audio/gen_laststand_sounds.sh <ffmpeg.exe> [musica.mp3]
set -euo pipefail
FF="$1"
MUSIC="${2:-}"
OUT="$(cd "$(dirname "$0")/../.." && pwd)/src/main/resources/assets/aidirector/sounds/laststand"
mkdir -p "$OUT"
enc() { "$FF" -hide_banner -loglevel error -y "$@"; }

# Rejas de hierro que caen: parciales metálicos inarmónicos + golpe grave + chasquido de ruido, con eco de sala.
enc -f lavfi -i "aevalsrc='0.45*exp(-2.6*t)*sin(2*PI*196*t)+0.32*exp(-3.4*t)*sin(2*PI*523*t)+0.24*exp(-5*t)*sin(2*PI*911*t)+0.18*exp(-7*t)*sin(2*PI*1471*t)+0.11*exp(-10*t)*sin(2*PI*2213*t)+0.08*exp(-13*t)*sin(2*PI*3307*t)+0.9*exp(-16*t)*sin(2*PI*52*t)+(random(0)*2-1)*0.55*exp(-30*t)':s=44100:d=2.2" \
    -af "aecho=0.8:0.55:70|160|290:0.35|0.22|0.12,highpass=f=35,volume=6dB,alimiter=limit=0.95,afade=t=out:st=1.7:d=0.5" -ac 2 -c:a libvorbis -q:a 6 "$OUT/gate_slam.ogg"

# Golpe de título: caída de un sub-grave con estallido de ruido filtrado y cola larga.
enc -f lavfi -i "aevalsrc='0.95*exp(-2.2*t)*sin(2*PI*(38+70*exp(-6*t))*t)+(random(0)*2-1)*0.5*exp(-14*t)':s=44100:d=2.6" \
    -af "lowpass=f=2400,aecho=0.8:0.5:90|210:0.3|0.15,volume=8dB,alimiter=limit=0.95,afade=t=out:st=2.0:d=0.6" -ac 2 -c:a libvorbis -q:a 6 "$OUT/boom.ogg"

# Choque de puños: golpe seco y corto con un chasquido.
enc -f lavfi -i "aevalsrc='0.9*exp(-28*t)*sin(2*PI*(95+60*exp(-40*t))*t)+(random(0)*2-1)*0.7*exp(-70*t)':s=44100:d=0.6" \
    -af "aecho=0.6:0.4:40|90:0.25|0.12,volume=12dB,alimiter=limit=0.95" -ac 2 -c:a libvorbis -q:a 6 "$OUT/impact.ogg"

# Barrido de cámara: ruido con envolvente de campana, filtrado en banda.
enc -f lavfi -i "aevalsrc='(random(0)*2-1)*0.9*pow(sin(PI*t/0.55),3)':s=44100:d=0.55" \
    -af "bandpass=f=1100:width_type=o:w=2.2,volume=2.2,alimiter=limit=0.9" -ac 2 -c:a libvorbis -q:a 6 "$OUT/whoosh.ogg"

# Tensión de fondo de toda la cinemática (17 s): grave sostenido que crece, con latidos que aceleran.
enc -f lavfi -i "aevalsrc='(0.30*sin(2*PI*55*t)+0.20*sin(2*PI*82.6*t)*(0.6+0.4*sin(2*PI*0.3*t))+0.10*sin(2*PI*110.4*t)+(random(0)*2-1)*0.06)*pow(t/17,1.4)+0.55*exp(-9*mod(t*(1+t/12),1))*sin(2*PI*48*t)*pow(t/17,0.8)':s=44100:d=17" \
    -af "lowpass=f=900,alimiter=limit=0.9,afade=t=in:d=1.5,afade=t=out:st=16.3:d=0.7" -ac 2 -c:a libvorbis -q:a 5 "$OUT/drone.ogg"

# Música del combate (la aporta el usuario): estéreo, volumen normalizado.
if [ -n "$MUSIC" ]; then
  enc -i "$MUSIC" -af "loudnorm=I=-14:TP=-1:LRA=11,aresample=44100" -ac 2 -c:a libvorbis -q:a 5 "$OUT/music.ogg"
fi
ls -la "$OUT"
