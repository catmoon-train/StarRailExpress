"""原创 Breach 音效。依赖：numpy、scipy、soundfile>=0.13（带 Vorbis 的 libsndfile）。
生成：python -X utf8 -B tools/breach_audio/generate.py
仅补齐缺失音频：加 --missing-only；仅解码检查：加 --check。可用 BREACH_OPENAL 指定 OpenAL Soft 动态库路径。
"""
import argparse
import ctypes as c
import io
import json
import os
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile

import numpy as np
import soundfile as sf
from scipy.signal import butter, resample_poly, sosfilt

ROOT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/breach'
RATE = 48000
KILLS = dict(zip(('kill1', 'kill2', 'kill3', 'kill4', 'kill5'), (62, 66, 69, 71, 74)))
# 起点（秒）、MIDI 音高、时值（秒）。短促信号与回合终止的和声分开编排。
CUES = {
    'plant': [(0, 57, .19), (.086, 64, .17), (.18, 63, .38)],
    'defuse': [(0, 79, .15), (.066, 76, .18), (.145, 69, .39), (.149, 62, .46)],
    'pulse': [(0, 83, .122)],
    'win': [(0, 57, .34), (.103, 62, .28), (.174, 66, .32), (.313, 69, .73),
            (.316, 50, .81), (.32, 66, .72), (.446, 76, .59)],
    'loss': [(0, 62, .43), (.132, 57, .41), (.296, 53, .69), (.302, 46, .76)],
    'live': [(0, 50, .2), (.098, 50, .17), (.19, 69, .29), (.193, 62, .28)],
    'buy': [(0, 71, .145), (.058, 78, .215)],
}
# 同一组音符反向排列，区别于进入购买阶段的 buy。
TRANSACTIONS = {
    'purchase': [(0, 74, .10), (.042, 78, .12), (.098, 83, .23)],
    'refund': [(0, 83, .11), (.059, 78, .12), (.125, 74, .19)],
}
WORK = ('plant_work', 'defuse_work')
# 能量脉冲：起止频率、主体长度、余波长度、调制比和深度、瞬态噪声频段和增益。
VOICES = {
    'side':  (880, 188, .132, .212, 2.8, 1.3, (1650, 7200), .52),
    'smg':   (595, 242, .071, .104, 1.5, 2.1, (2200, 8600), .57),
    'shot':  (310,  95, .226, .368, 4.7, 3.0, ( 410, 5200), .85),
    'rifle': (520, 132, .155, .258, 3.1, 3.2, ( 920, 7600), .72),
    'scope': (1040, 110, .235, .564, 1.9, 1.6, (2300, 8700), .67),
    'heavy': (252,  78, .304, .462, 2.1, 4.2, ( 220, 3700), .70),
}
EVENTS = (*KILLS, 'head', 'hit', *CUES, *VOICES, 'reload', *WORK, *TRANSACTIONS,
          'swipe', 'heavy_swipe', 'armor_break', 'dry')


def openal_path(tmp):
    if os.getenv('BREACH_OPENAL'):
        return Path(os.environ['BREACH_OPENAL']).resolve()
    gradle = Path(os.getenv('GRADLE_USER_HOME', Path.home() / '.gradle'))
    mc = Path(os.getenv('APPDATA', Path.home())) / '.minecraft'
    for folder in (gradle / 'caches/modules-2/files-2.1/org.lwjgl/lwjgl-openal',
                   mc / 'libraries/org/lwjgl/lwjgl-openal'):
        for jar in sorted(folder.glob('**/*-natives-windows.jar'), reverse=True):
            with ZipFile(jar) as archive:
                for member in archive.namelist():
                    if member.endswith('/OpenAL.dll') or member == 'OpenAL.dll':
                        print('LWJGL:', jar.name)
                        dll = Path(tmp) / 'OpenAL.dll'
                        dll.write_bytes(archive.read(member))
                        return dll
    raise FileNotFoundError('未找到本机 LWJGL Windows x64 原生库，请设置 BREACH_OPENAL')


class Mixer:
    """ALC_SOFT_loopback：每个声部使用独立的 AL 缓冲区和声源，同步启动。"""
    def __init__(self, lib):
        self.al = lib
        ptr, i, ids = c.c_void_p, c.c_int, c.POINTER(c.c_uint)
        def bind(name, result, *args):
            fn = getattr(lib, name)
            fn.restype, fn.argtypes = result, args

        bind('alcLoopbackOpenDeviceSOFT', ptr, c.c_char_p)
        bind('alcCreateContext', ptr, ptr, c.POINTER(i))
        bind('alcMakeContextCurrent', c.c_byte, ptr)
        bind('alcRenderSamplesSOFT', None, ptr, ptr, i)
        bind('alcGetError', i, ptr)
        bind('alcDestroyContext', None, ptr)
        bind('alcCloseDevice', c.c_byte, ptr)
        bind('alGetString', c.c_char_p, i)
        bind('alGetError', i)
        for name in ('alGenBuffers', 'alGenSources', 'alSourcePlayv', 'alDeleteSources', 'alDeleteBuffers'):
            bind(name, None, i, ids)
        bind('alBufferData', None, c.c_uint, i, ptr, i, i)
        bind('alSourcei', None, c.c_uint, i, i)
        bind('alSourcef', None, c.c_uint, i, c.c_float)

    def __enter__(self):
        al = self.al
        self.dev = al.alcLoopbackOpenDeviceSOFT(None)
        if not self.dev:
            raise RuntimeError('OpenAL Soft loopback 初始化失败')
        # ALC_FREQUENCY、ALC_MONO_SOFT、ALC_FLOAT_SOFT、关闭自动限幅。
        attrs = (c.c_int * 9)(0x1007, RATE, 0x1990, 0x1500, 0x1991, 0x1406, 0x199A, 0, 0)
        self.ctx = al.alcCreateContext(self.dev, attrs)
        if not self.ctx or not al.alcMakeContextCurrent(self.ctx):
            self.close()
            raise RuntimeError('需要支持单声道浮点渲染的 OpenAL Soft')
        print(al.alGetString(0xB003).decode(), al.alGetString(0xB002).decode())
        return self

    def close(self):
        if self.ctx:
            self.al.alcMakeContextCurrent(None)
            self.al.alcDestroyContext(self.ctx)
        self.al.alcCloseDevice(self.dev)

    def __exit__(self, *exc):
        self.close()

    def render(self, layers):
        al, n = self.al, len(layers)
        buffers, sources = (c.c_uint * n)(), (c.c_uint * n)()
        al.alGenBuffers(n, buffers)
        al.alGenSources(n, sources)
        for src, buf, (pcm, gain) in zip(sources, buffers, layers):
            al.alBufferData(buf, 0x10010, pcm.ctypes.data, pcm.nbytes, RATE)  # AL_FORMAT_MONO_FLOAT32
            al.alSourcei(src, 0x1009, buf)  # AL_BUFFER
            al.alSourcef(src, 0x100A, gain)  # AL_GAIN
        al.alSourcePlayv(n, sources)
        out = np.empty(max(len(pcm) for pcm, _ in layers) + 480, np.float32)
        al.alcRenderSamplesSOFT(self.dev, out.ctypes.data, out.size)
        al.alDeleteSources(n, sources)
        al.alDeleteBuffers(n, buffers)
        if al.alGetError() or al.alcGetError(self.dev):
            raise RuntimeError('OpenAL 离线混音失败')
        return out.astype(float)


def hz(note):
    return 440 * 2 ** ((note - 69) / 12)


def synth(event):
    # 全部从振荡器和限带噪声构造，无外部采样；每个事件各自固定随机种子。
    rng = np.random.default_rng(int.from_bytes(event.encode(), 'big'))
    layers = []

    def add(start, t, signal, gain, attack, decay):
        env = (1 - np.exp(-t / attack)) * np.exp(-decay * t / t[-1])
        env *= np.minimum(1, (t[-1] - t) / .008)
        pcm = np.pad((signal * env).astype(np.float32), (round(RATE * start), 0))
        layers.append((pcm, gain))

    def tone(start, length, freq, gain, end=None, ratio=2, index=.36, attack=.0015, decay=4):
        t = np.arange(round(RATE * length)) / RATE
        # 指数滑音的解析相位，调制深度比基音更早衰减。
        end = freq if end is None else end
        tau = length * .115
        phase = 2 * np.pi * (end * t + (freq - end) * tau * (1 - np.exp(-t / tau)))
        signal = np.sin(phase + index * np.exp(-8 * t / length) * np.sin(ratio * phase))
        add(start, t, signal, gain, attack, decay)

    def dust(start, length, band, gain, attack=.0006, swell=False):
        t = np.arange(round(RATE * length)) / RATE
        noise = sosfilt(butter(3, band, 'bandpass', fs=RATE, output='sos'), rng.normal(size=t.size))
        noise /= noise.std()
        if swell:  # 气流从远及近再消散，避免敲击式起音。
            noise *= np.sin(np.pi * t / t[-1]) ** 2
        add(start, t, noise, gain, attack, 0 if swell else 5)

    def bell(start, length, note, gain):
        f = hz(note)
        tone(start, length, f, gain, ratio=3.01, index=.57)
        tone(start + .003, length * .53, f * 2.007, gain * .32, ratio=1.5)
        tone(start + .043, length * .87, f * .997, gain * .18, attack=.012)

    if event in KILLS:
        note = KILLS[event]
        rank = int(event[-1])
        dust(0, .065, (2400, 7600), .21)
        tone(0, .123, 265, .48, 92)
        bell(.003, .235, note, .95)
        bell(.072, .252 + .041 * rank, note + 7, .86)
        if rank >= 3:
            bell(.144, .28, note + 12, .54)
        if rank == 5:
            bell(.218, .421, note + 16, .49)
            tone(.19, .468, hz(note - 12), .39, attack=.021)
    elif event == 'hit':  # 短闷的中频点触，连续叠放时不留高音。
        dust(0, .034, (860, 3840), .42, attack=.0003)
        tone(0, .068, 960, .87, 340, 2.4, 1.5, attack=.0005)
        tone(.004, .074, 490, .58, 214, index=.15)
    elif event == 'head':  # 清亮的上行五度，与击杀提示错开音区。
        dust(0, .041, (3600, 8800), .34, attack=.0003)
        tone(0, .105, hz(86), .86, ratio=2.71, index=.65, attack=.0004)
        tone(.025, .184, hz(93), .82, index=.16)
        tone(.027, .131, hz(93) * 2.012, .25, index=.08)
    elif event == 'armor_break':  # 能量屏障下坠，碎片依次脱落。
        tone(0, .174, 730, .96, 129, 2.64, 3.2, attack=.0005)
        dust(0, .126, (600, 5400), .53)
        for start, f, gain in ((.006, 3180, .66), (.021, 2460, .57), (.049, 1790, .46),
                               (.063, 1250, .37), (.096, 930, .24)):
            tone(start, .108, f, gain, f * .84, 1.43, .9, attack=.0003)
            dust(start, .036, (2900, 8650), gain * .53)
    elif event == 'dry':  # 空能量槽：两下短促的空心轻扣，不带低频冲击。
        for start, f, gain in ((0, 1490, .8), (.043, 980, .56)):
            dust(start, .024, (1400, 5700), gain * .43, attack=.0002)
            tone(start, .048, f, gain, f * .93, 2.37, 1.25, attack=.0003)
    elif event in CUES:
        for start, note, length in CUES[event]:
            bell(start, length, note, .83 if note > 69 else .98)
        if event in ('live', 'win', 'loss'):
            tone(0, .293, 224, .93, 73, 2.6, 1.6)
            dust(0, .352, (380, 4800), .26)
        if event == 'loss':
            tone(.3, .732, 174, .7, 79, 2.06, 2.3, attack=.025)
        if event == 'plant':
            tone(.167, .352, 148, .76, 83)
        if event == 'defuse':
            dust(0, .282, (3200, 7700), .17, .026)
    elif event in VOICES:
        f, end, body, tail, ratio, index, band, hiss = VOICES[event]
        # 短促亮边、调频主体和稍晚到达的低频分开衰减；余波逐层变暗。
        dust(0, min(.064, body * .34), band, hiss, attack=.0002)
        tone(0, body, f, 1, end, ratio, index, attack=.0005)
        tone(.003, body * 1.14, end * 1.83, .89, end * .69, 2.03, .69, attack=.002)
        dust(.004, body * .81, (end * 2, band[1] * .53), .41, attack=.002)
        dust(.012, tail, (140, 1180), .31, attack=.012)
        if event == 'side':  # 明亮短弧，收尾带一声电子弹跳。
            tone(.001, .071, 1820, .56, 720, 1.47, 1.1)
            tone(.032, .113, 690, .34, 1010, 2.14, .56)
        elif event == 'smg':  # 极短逆向扫频，给下一次起音留空。
            tone(.009, .052, 468, .59, 1590, 2.2, 1.2, attack=.0007)
            dust(.019, .041, (1300, 4750), .26)
        elif event == 'shot':  # 错开的粒子簇从亮到暗散开。
            for delay, high, gain in ((.006, 7800, .64), (.015, 6200, .57), (.023, 5100, .49),
                                      (.041, 3600, .38), (.064, 2420, .27)):
                dust(delay, .118, (370, high), gain)
            dust(.024, .272, (95, 490), .38, attack=.009)
        elif event == 'rifle':  # 锐利的切分脉冲和较暗的回弹。
            tone(.002, .097, 1790, .67, 405, 2.5, 1.9, attack=.0004)
            dust(.016, .082, (1130, 5150), .42)
            tone(.027, .141, 550, .44, 170, 3.21, 1.6)
        elif event == 'scope':  # 玻璃质的长滑音，回声逐次降低调制深度。
            for delay, gain, depth in ((.002, .69, 1.24), (.104, .23, .65), (.191, .10, .26)):
                tone(delay, .372, 2410, gain, 603, 1.49, depth)
            dust(.042, .419, (690, 3100), .16, attack=.024)
        elif event == 'heavy':  # 错峰双脉冲，低频余震慢于主体。
            tone(.039, .385, 182, 1.02, 58, 3, 2.7, attack=.003)
            dust(.041, .197, (240, 2650), .49)
            dust(.054, .374, (76, 345), .34, attack=.019)
    elif event == 'reload':
        for start, f in ((0, 713), (.056, 490), (.302, 924), (.397, 440)):
            dust(start, .095, (830, 5400), .49)
            tone(start, .11, f, .73, f * .42, 4.2, 3.1)
        tone(.086, .294, 176, .53, 882, 2.2, 1.4, attack=.066, decay=1.7)
        bell(.413, .198, 78, .52)
    elif event == 'plant_work':  # 低音双击，第二下更实。
        for start, f, gain in ((0, 230, .68), (.072, 345, 1)):
            dust(start, .043, (780, 3700), .24)
            tone(start, .092, f * 1.65, gain, f, 3.3, 1.1)
    elif event == 'defuse_work':  # 单次高音下滑，叠一层细短的摩擦声。
        dust(0, .137, (2900, 6800), .23, .009)
        tone(.006, .174, 1510, .79, 684, 2.01, .24, attack=.007, decay=3)
        tone(.011, .103, 2280, .26, 1026, attack=.009)
    elif event in TRANSACTIONS:
        for start, note, length in TRANSACTIONS[event]:
            bell(start, length, note, .78)
            tone(start, .047, hz(note) * 3.12, .24, ratio=1.47, index=1.2)
        dust(0, .045, (2200, 6800), .16)
    elif event == 'swipe':
        dust(0, .103, (1200, 6200), .54, swell=True)
        dust(.019, .128, (530, 1900), .84, swell=True)
        dust(.053, .126, (240, 680), .58, swell=True)
    elif event == 'heavy_swipe':  # 更长的蓄势，重心随气流下移。
        dust(0, .188, (620, 3100), .41, swell=True)
        dust(.039, .214, (260, 1040), .75, swell=True)
        dust(.089, .252, (85, 330), 1, swell=True)
        tone(.104, .225, 188, .69, 77, attack=.047, decay=2.5)
    return layers


def encode(event, audio):
    # 去直流、软饱和；频繁叠放的提示音预留更多余量。
    audio = sosfilt(butter(2, 34, 'highpass', fs=RATE, output='sos'), audio)
    audio = np.tanh(2.1 * audio / np.max(np.abs(audio)))
    audio[-480:] *= np.linspace(1, 0, 480)
    target = {'pulse': -9, 'hit': -7, 'head': -5.5, 'armor_break': -6, 'dry': -9,
              'smg': -6, 'rifle': -5.5, 'buy': -7, 'reload': -6,
              'plant_work': -9, 'defuse_work': -9, 'purchase': -7, 'refund': -7,
              'swipe': -6, 'heavy_swipe': -5}.get(event, -4.5)
    audio *= 10 ** (target / 20) / np.max(np.abs(audio))
    data = io.BytesIO()
    sf.write(data, audio, RATE, format='OGG', subtype='VORBIS', compression_level=.28)
    return data.getvalue()


def validate(manifest, clips):
    if set(manifest) != set(EVENTS):
        raise ValueError('事件集合不匹配')
    print('event          ms     peak    4xPeak     RMS  (dBFS)')
    for name in EVENTS:
        if manifest[name]['sounds'] != ['breach:' + name]:
            raise ValueError(f'{name}: 资源映射错误')
        with sf.SoundFile(io.BytesIO(clips[name])) as f:
            if (f.format, f.subtype, f.channels, f.samplerate) != ('OGG', 'VORBIS', 1, RATE):
                raise ValueError(f'{name}: 文件格式错误')
            pcm = f.read()
            if not 0 < len(pcm) == f.frames or not np.isfinite(pcm).all():
                raise ValueError(f'{name}: 解码失败')
        peak, oversampled, rms = 20 * np.log10([np.max(np.abs(pcm)),
            np.max(np.abs(resample_poly(pcm, 4, 1))), np.sqrt(np.mean(pcm ** 2))])
        print(f'{name:12} {len(pcm) * 1000 / RATE:4.0f} {peak:8.2f} {oversampled:9.2f} {rms:8.2f}')
        if name in WORK and len(pcm) > RATE * .25:
            raise ValueError(f'{name}: 持续交互提示音过长')
        if not (-30 < rms < -11 and -12 < peak and oversampled < -1):
            raise ValueError(f'{name}: 音量越界')
        if name in KILLS:
            attack = pcm[:round(.071 * RATE)]
            pitch = np.argmax(np.abs(np.fft.rfft(attack * np.hanning(len(attack)), RATE)))
            if abs(pitch - hz(KILLS[name])) > 5:
                raise ValueError(f'{name}: 起音基频异常 {pitch} Hz')
    print(f'{len(clips)} 个事件校验通过，OGG 共 {sum(map(len, clips.values()))} 字节')


def render(path, events):
    with Mixer(c.CDLL(str(path))) as mixer:
        return {name: encode(name, mixer.render(synth(name))) for name in events}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--check', action='store_true', help='只检查磁盘上的清单与音频')
    mode.add_argument('--missing-only', action='store_true', help='保留已有 OGG，仅生成缺失音频并更新清单')
    args = parser.parse_args()
    manifest_path = ROOT / 'sounds.json'
    paths = {name: ROOT / 'sounds' / (name + '.ogg') for name in EVENTS}
    if args.check:
        validate(json.loads(manifest_path.read_text(encoding='utf-8')),
                 {name: path.read_bytes() for name, path in paths.items()})
        return
    manifest = {name: {'sounds': ['breach:' + name]} for name in EVENTS}
    pending = [name for name, path in paths.items() if not args.missing_only or not path.exists()]
    clips = {name: path.read_bytes() for name, path in paths.items() if name not in pending}
    if pending:
        with TemporaryDirectory(dir=os.environ.get('PI_SCRATCH_DIR')) as tmp:
            # 在子进程加载原生库，退出后 Windows 才能可靠地删除临时 DLL。
            with ProcessPoolExecutor(max_workers=1) as pool:
                clips.update(pool.submit(render, openal_path(tmp), pending).result())
    validate(manifest, clips)
    (ROOT / 'sounds').mkdir(parents=True, exist_ok=True)
    for name in pending:
        paths[name].write_bytes(clips[name])
    manifest_path.write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8', newline='\n')


if __name__ == '__main__':
    main()
