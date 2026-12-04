"""Self-hosted Marketing render queue. No social credentials or outbound publishing."""
import argparse
import contextlib
import datetime as dt
import fcntl
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import wave

WIDTH, HEIGHT = 1080, 1920
MAX_SECONDS = 60
FPS = 30
ID = re.compile(r"[a-zA-Z0-9_-]{8,64}")
VOICE_NAMES = {"pf_dora", "pm_alex"}

def config(input_dir, key):
    if not ID.fullmatch(key):
        raise ValueError("Identificador inválido")
    job = input_dir / key
    def asset(name, suffix):
        if not isinstance(name, str) or Path(name).name != name or not name.endswith(suffix):
            raise ValueError("Nome inválido de mídia")
        path = job / name
        if not path.is_file() or path.is_symlink():
            raise ValueError("Arquivo ausente ou inválido")
        return path
    manifest = asset("job.json", ".json")
    if manifest.stat().st_size > 16_000:
        raise ValueError("Manifesto acima de 16 kB")
    data = json.loads(manifest.read_text())
    if not isinstance(data, dict):
        raise ValueError("O manifesto precisa ser um objeto JSON")
    if data.get("demo_ficticia") is not True:
        raise ValueError("Somente demonstrações fictícias ou próprias para publicação")
    for field, limit in {"gancho":72, "cta":50, "roteiro":440}.items():
        if not isinstance(data.get(field), str) or not 1 <= len(data[field].strip()) <= limit:
            raise ValueError(f"{field}: comprimento inválido")
        if any(ord(c) < 32 for c in data[field]):
            raise ValueError("Texto não pode conter caracteres de controle")
    if data.get("voz", "pf_dora") not in VOICE_NAMES:
        raise ValueError("Voz não suportada")
    preset = data.get("preset")
    if preset not in (None, "caixinha"):
        raise ValueError("Preset não suportado")
    if bool(preset) == bool(data.get("clip")):
        raise ValueError("Informe somente um preset ou um arquivo de vídeo")
    data["clip"] = asset(data["clip"], (".mp4",".webm")) if not preset else None
    if data["clip"] and data["clip"].stat().st_size > 64*1024*1024:
        raise ValueError("Clipe acima de 64 MiB")
    data["captions"] = asset(data["legendas"], ".srt") if data.get("legendas") else None
    # Optional brand asset must be reviewed and supplied alongside the clip.
    data["logo"] = asset(data["logo"], ".png") if data.get("logo") else None
    if data["captions"] and data["captions"].stat().st_size > 16000:
        raise ValueError("Legenda acima de 16 kB")
    if data["logo"] and data["logo"].stat().st_size > 3*1024*1024:
        raise ValueError("Logo acima de 3 MiB")
    return data

def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True, timeout=150)

def probe(path):
    return json.loads(run("ffprobe", "-v", "error", "-protocol_whitelist", "file",
                          "-format_whitelist","mov,matroska,webm","-show_streams", "-show_format", "-of", "json", str(path)).stdout)

def duracao(info):
    raw = float(info["format"]["duration"])
    if not math.isfinite(raw) or not 0 < raw <= MAX_SECONDS:
        raise ValueError("O clipe deve ter de 1 a 60 segundos")
    return raw

def synthesize(roteiro, voice, models, dest):
    import numpy as np
    from kokoro_onnx import Kokoro
    engine = Kokoro(str(models / "kokoro-v1.0.onnx"), str(models / "voices-v1.0.bin"))
    audio, rate = engine.create(roteiro, voice=voice, speed=.96, lang="pt-br")
    with wave.open(str(dest), "wb") as output:
        output.setparams((1, 2, rate, 0, "NONE", "not compressed"))
        output.writeframes((np.clip(audio, -.99, .99)*32000).astype("<i2").tobytes())
    return len(audio)/rate

def artwork(job, folder):
    from PIL import Image, ImageDraw, ImageFont
    fonts = "/usr/share/fonts/truetype/dejavu/"
    def font(size):
        return ImageFont.truetype(fonts + "DejaVuSans-Bold.ttf", size)
    def block(d, xy, message, size, width, fill, hspace=1.23):
        f=font(size)
        words=message.split()
        rows=[""]
        for w in words:
            s=(rows[-1]+" "+w).strip()
            if d.textlength(s,font=f)<=width:
                rows[-1]=s
            else:
                if not rows[-1] or d.textlength(w,font=f)>width:
                    raise ValueError("Uma palavra não cabe na arte")
                rows.append(w)
        if len(rows)>3:
            raise ValueError("Use um texto mais curto para a arte")
        x,y=xy
        for i,line in enumerate(rows):
            d.text((x,y+round(i*size*hspace)),line,fill=fill,font=f,anchor="mt")
    overlay=Image.new("RGBA",(WIDTH,HEIGHT),(0,0,0,0)); d=ImageDraw.Draw(overlay)
    for y in range(365):
        alpha=round(250*(1-y/365)**1.1)
        d.line((0,y,WIDTH,y),fill=(5,16,33,alpha))
    block(d,(540,125),job["gancho"],72,934,"#F6F9FF")
    d.rounded_rectangle((56,47,323,97),18,fill="#102746")
    d.text((190,72),"DADOS FICTÍCIOS",font=font(22),fill="#A9E6FC",anchor="mm")
    overlay.save(folder/"hook.png")
    outro=Image.new("RGBA",(WIDTH,HEIGHT),(6,18,36,233));d=ImageDraw.Draw(outro)
    if job["logo"]:
        logo=Image.open(job["logo"]).convert("RGBA")
        logo.thumbnail((195,195))
        outro.alpha_composite(logo,((1080-logo.width)//2,490))
    d.text((540,746),"NordTool",font=font(72),fill="white",anchor="mm")
    d.rounded_rectangle((103,917,977,1227),38,fill="#78E3FA")
    block(d,(540,991),job["cta"],60,780,"#0D2742")
    outro.save(folder/"outro.png")

def render(job, path, models, frontend_dist=None):
    clip = job["clip"]
    if not clip:
        if frontend_dist is None:
            raise ValueError("O preset exige montagem do frontend compilado")
        clip = path/"capturado.webm"
        capture = Path(__file__).with_name("capture-caixinha.cjs")
        run("node",str(capture),str(frontend_dist),str(clip))
    meta=probe(clip); clip_time=duracao(meta)
    stream=next((x for x in meta["streams"] if x["codec_type"] == "video"), None)
    if not stream or not 1 <= stream["width"] <= 3840 or not 1 <= stream["height"] <= 3840:
        raise ValueError("Vídeo de entrada inválido")
    wav=path/"voice.wav"
    voice_len=synthesize(job["roteiro"],job.get("voz","pf_dora"),models,wav)
    total=round(max(clip_time,voice_len+0.45)+2.6,3)
    if total>MAX_SECONDS or voice_len>clip_time+3:
        raise ValueError("A locução é longa demais para a demonstração")
    artwork(job,path)
    captions=""
    if job["captions"]:
        shutil.copyfile(job["captions"],path/"captions.srt")
        caps=str(path/"captions.srt")
        if not re.fullmatch(r"[/a-zA-Z0-9_.-]+",caps):
            raise ValueError("A raiz da fila contém caracteres incompatíveis")
        captions=f",subtitles={caps}:force_style='FontName=DejaVu Sans,FontSize=11,Outline=1.1,Shadow=0.35,MarginV=45'"
    video=(f"[0:v]fps={FPS},scale={WIDTH}:{HEIGHT}:force_original_aspect_ratio=decrease,"
           f"pad={WIDTH}:{HEIGHT}:(ow-iw)/2:(oh-ih)/2:color=0x061727,setsar=1,"
           f"tpad=stop_mode=clone:stop_duration={total},trim=duration={total}[screen];"
           "[screen][1:v]overlay=enable='lt(t,2.35)'[intro];"
           f"[intro][2:v]overlay=enable='gte(t,{total-2.5})'{captions}[v];"
           "[3:a]highpass=f=65,acompressor=threshold=0.18:ratio=2.3,"
           "alimiter=limit=0.91,adelay=100,apad[a]")
    export=path/"video.mp4"
    run("ffmpeg","-nostdin","-v","error","-protocol_whitelist","file","-format_whitelist","mov,matroska,webm","-i",str(clip),
        "-i",str(path/"hook.png"),"-i",str(path/"outro.png"),"-i",str(wav),"-filter_complex_threads","2",
        "-filter_complex",video,"-map","[v]","-map","[a]","-t",str(total),"-c:v","libx264","-preset","veryfast",
        "-threads","3","-crf","20","-pix_fmt","yuv420p","-c:a","aac","-b:a","128k","-movflags","+faststart",str(export))
    run("ffmpeg","-nostdin","-v","error","-i",str(export),"-frames:v","1",str(path/"imagem.png"))
    if export.stat().st_size > 20*1024*1024:
        raise ValueError("Vídeo acima do limite de 20 MiB para prévia")
    dest=probe(export)
    if abs(duracao(dest)-total)>.1 or not {"audio","video"}.issubset({s["codec_type"] for s in dest["streams"]}):
        raise ValueError("Validação do MP4 falhou")
    (path/"resultado.json").write_text(json.dumps({"estado":"PRONTO_PARA_REVISAO","duracao":total,
        "video":"video.mp4","imagem":"imagem.png","temLegendas":bool(job["captions"]),
        "sha256":hashlib.sha256(export.read_bytes()).hexdigest(),"publicado":False},indent=2))
    for name in ("voice.wav","hook.png","outro.png","captions.srt","capturado.webm"):
        (path/name).unlink(missing_ok=True)

@contextlib.contextmanager
def worker_lock(root):
    with (root/".worker.lock").open("a") as lock:
        try:
            fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        except BlockingIOError:
            yield False
            return
        yield True

def process(root, model_root, daily_limit, render_fn=render):
    incoming, ready, failed=(root/d for d in ("entrada","prontos","falhas"))
    for d in (incoming,ready,failed):
        d.mkdir(parents=True,exist_ok=True)
    with worker_lock(root) as acquired:
        if not acquired:
            return "OUTRO_RENDER_EM_ANDAMENTO"
        now=dt.datetime.now(dt.timezone.utc)
        successful=[r for r in ready.glob("*/resultado.json") if
                    dt.datetime.fromtimestamp(r.stat().st_mtime,dt.timezone.utc).date()==now.date()]
        if len(successful)>=daily_limit:
            return "LIMITE_LOCAL_DE_PRODUCAO"
        for entry in sorted(incoming.iterdir(),key=lambda p:p.name):
            if not ID.fullmatch(entry.name) or not entry.is_dir() or entry.is_symlink():
                continue
            key=entry.name; dest=ready/key; error=failed/(key+".json")
            if dest.exists() or error.exists() or not (entry/"job.json").is_file():
                continue
            temp=Path(tempfile.mkdtemp(prefix="tmp-"+key+"-",dir=ready))
            try:
                render_fn(config(incoming,key),temp,model_root)
                temp.replace(dest)
                return "PRONTO_PARA_REVISAO"
            except (ValueError, RuntimeError, KeyError, OSError, subprocess.SubprocessError) as e:
                error.write_text(json.dumps({"estado":"FALHOU","tipo":type(e).__name__},indent=2))
                raise
            finally:
                shutil.rmtree(temp,ignore_errors=True)
        return "SEM_PECAS_NA_FILA"

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("--fila",type=Path,required=True)
    parser.add_argument("--modelos",type=Path,required=True)
    parser.add_argument("--limite-diario",type=int,default=48)
    parser.add_argument("--frontend-dist",type=Path)
    args=parser.parse_args()
    if not 1<=args.limite_diario<=48:
        parser.error("--limite-diario deve ser de 1 a 48")
    print(process(args.fila.resolve(),args.modelos.resolve(),args.limite_diario,
                  lambda job, dest, models: render(job, dest, models, args.frontend_dist)))
