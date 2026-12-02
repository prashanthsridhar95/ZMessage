#!/usr/bin/env python3
"""Zyke Phone call screen mocks (docs/SUITE_DESIGN.md, phase 2): incoming, ongoing, sound outputs, keypad and call waiting. Reuses mocks.py.
Usage: python3 mocks_incall.py [outdir]   (run from docs/design/suite; needs Google Chrome and Pillow)."""
import mocks
from mocks import ic, avatar, status

mocks.CSS += """
.callcol{position:absolute;top:28px;left:0;right:0;bottom:0;padding:12px 20px 16px;display:flex;flex-direction:column;justify-content:space-between;align-items:center}
.who{display:flex;flex-direction:column;align-items:center;gap:8px;text-align:center;width:100%%}
.who h1{font:800 32px/1.15 PJ;letter-spacing:-.5px}.w320 .who h1{font-size:28px}
.who .num{font:500 15px PJ;color:var(--muted)}
.who .st{font:700 26px PJ;color:var(--acci);font-variant-numeric:tabular-nums}.who .st.q{font:700 18px PJ}
.em{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;background:var(--wash2);color:var(--acci);padding:4px 16px;border-radius:14px}
.demo{font:700 12px PJ;background:var(--wash2);color:var(--acci);padding:8px 16px;border-radius:18px;text-align:center}
.bigs{display:flex;width:100%%;justify-content:space-around}
.bigb{display:flex;flex-direction:column;align-items:center;gap:8px;font:700 15px PJ}
.big{width:80px;height:80px;display:flex;align-items:center;justify-content:center}
.big.acc{background:var(--acc);color:var(--on)}.big.red{background:var(--err);color:var(--onerr)}
.smalls{display:flex;width:100%%;justify-content:space-around;margin-bottom:22px}
.cb{display:flex;flex-direction:column;align-items:center;gap:4px;font:500 12px PJ;color:var(--ink);flex:1}
.cb .pb{width:64px;height:64px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center}
.cb.on .pb{background:var(--acc);color:var(--on)}.cb.dis{opacity:.4}
.grid2{display:grid;grid-template-columns:repeat(3,1fr);gap:16px 8px;padding:16px 12px}
.endb{display:flex;align-items:center;justify-content:center;height:72px;width:176px;border-radius:36px;background:var(--err);color:var(--onerr);margin:14px auto 0}
.slrow{display:flex;gap:12px;width:100%%;align-items:flex-start}
.dec{display:flex;flex-direction:column;align-items:center;gap:6px;font:700 15px PJ}
.dec .c{width:72px;height:72px;border-radius:36px;background:var(--err);color:var(--onerr);display:flex;align-items:center;justify-content:center}
.sl{flex:1;height:72px;border-radius:36px;padding-left:72px;background:var(--wash2);position:relative;display:flex;align-items:center;justify-content:center;font:700 14px PJ;color:var(--acci);overflow:hidden}
.sl .sh{position:absolute;top:0;bottom:0;left:42%%;width:80px;background:linear-gradient(90deg,transparent,color-mix(in srgb,var(--paper) 70%%,transparent),transparent)}
.sl .th2{position:absolute;left:8px;top:8px;width:56px;height:56px;border-radius:28px;background:var(--acc);color:var(--on);display:flex;align-items:center;justify-content:center}
.ret{position:absolute;top:0;left:0;right:0;height:76px;background:var(--acc);color:var(--on);display:flex;align-items:flex-end;padding:0 20px 12px;gap:12px;font:700 15px PJ;z-index:5}
.ret span{flex:1}.ret b{font-variant-numeric:tabular-nums}
.hu{position:absolute;top:44px;left:12px;right:12px;background:var(--tray);border-radius:28px;padding:14px 16px;display:flex;flex-direction:column;gap:12px;box-shadow:0 6px 24px rgba(0,0,0,.25);z-index:6}
.hu .r{display:flex;align-items:center;gap:12px}.hu .r b{display:block;font:700 17px PJ}.hu .r small{font:500 13px PJ;color:var(--muted)}
.hu .bt{display:flex;gap:10px}.hu .bt div{flex:1;height:44px;border-radius:22px;display:flex;align-items:center;justify-content:center;gap:8px;font:700 15px PJ}
.hu .bt .a{background:var(--acc);color:var(--on)}.hu .bt .d{background:var(--err);color:var(--onerr)}
.hint{font:500 12px PJ;color:var(--muted);margin-top:10px}
.lower{width:100%%}
.scrim{position:absolute;inset:0;background:color-mix(in srgb,var(--ink) 40%%,transparent);z-index:7}
.sheet{position:absolute;left:0;right:0;bottom:0;background:var(--paper);border-radius:24px 24px 0 0;padding:18px 20px 20px;z-index:8;display:flex;flex-direction:column;gap:10px}
.sheet .ov{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--acci)}
.rr{display:flex;align-items:center;gap:16px;min-height:60px;font:600 16px PJ}.rr span{flex:1}.rr.sel{color:var(--acci)}
.tn{font:600 28px PJ;font-variant-numeric:tabular-nums;text-align:center;min-height:48px;color:var(--ink)}
.kp3{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}
.kp3 .kk{height:56px}.w320 .kp3 .kk{height:48px}
.closeq{text-align:center;font:700 15px PJ;color:var(--acci);padding:10px}
.wb{background:var(--tray);border-radius:24px;width:100%%;overflow:hidden}
.wb .th{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--acci);padding:12px 20px 8px;border-bottom:1px solid var(--hair)}
.wb .tb{padding:12px 16px;display:flex;flex-direction:column;gap:10px}.wb b{font:600 16px PJ}
.pair2{display:flex;gap:10px}.pair2 div{flex:1;height:48px;border-radius:24px;display:flex;align-items:center;justify-content:center;font:700 14px PJ}
.pair2 .a{background:var(--acc);color:var(--on)}.pair2 .d{background:var(--wash2);color:var(--acci)}
.held{display:flex;align-items:center;justify-content:space-between;background:var(--tray);border-radius:24px;padding:10px 16px;width:100%%;min-height:64px}
.held b{display:block;font:600 15px PJ}.held small{font:500 12px PJ;color:var(--muted)}
.held .sw{display:flex;align-items:center;gap:6px;height:44px;padding:0 16px;border-radius:22px;background:var(--wash2);color:var(--acci);font:700 14px PJ}
.ctx{font:500 13px PJ;color:var(--muted);text-align:center;line-height:1.35}
.chipm{display:inline-flex;align-items:center;gap:6px;height:36px;padding:0 14px;border-radius:18px;background:var(--wash2);color:var(--acci);font:700 13px PJ;margin-top:4px}
.recb{display:inline-flex;align-items:center;gap:8px;padding:4px 14px;border-radius:16px;background:var(--wash2);font:700 13px PJ}
.recb i{width:10px;height:10px;border-radius:5px;background:var(--err);display:inline-block}.recb em{font-style:normal;color:var(--muted);font-variant-numeric:tabular-nums}
.cb.rec.on .pb{background:var(--err);color:var(--onerr)}
.track{width:100%%;height:80px;border-radius:40px;background:var(--wash2);position:relative;display:flex;align-items:center;justify-content:center;font:700 16px PJ;color:var(--acci)}
.track .th2{position:absolute;left:4px;top:4px;width:72px;height:72px;background:var(--acc);color:var(--on);display:flex;align-items:center;justify-content:center}
.sum{font:500 15px PJ;color:var(--muted);text-align:center;margin-bottom:10px}
.pair3{display:flex;gap:10px;width:100%%;margin-bottom:10px}.pair3 div{flex:1;height:48px;border-radius:24px;display:flex;align-items:center;justify-content:center;font:700 14px PJ}
.pair3 .a{background:var(--acc);color:var(--on)}.pair3 .d{background:var(--wash2);color:var(--acci)}
.wide{width:100%%;height:48px;border-radius:24px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center;font:700 14px PJ;margin-bottom:10px}
.rrow{display:flex;align-items:center;gap:12px;min-height:64px;border-bottom:1px solid var(--hair)}.rrow .av{width:44px;height:44px}
.rrow .t1{font:600 16px PJ}.rrow .t2{font:500 12px PJ;color:var(--muted)}.rrow .tx{flex:1}
.badge{font:700 10px PJ;letter-spacing:1.2px;text-transform:uppercase;background:var(--wash2);color:var(--acci);padding:4px 10px;border-radius:12px}
.bar2{position:absolute;left:0;right:0;bottom:0;background:var(--tray);border-radius:24px 24px 0 0;padding:16px 20px 20px;display:flex;flex-direction:column;gap:10px}
.seek{height:44px;display:flex;align-items:center;gap:2px}.seek i{width:3px;border-radius:2px;background:var(--wash2)}.seek i.p{background:var(--acc)}
.playr{width:56px;height:56px;background:var(--acc);color:var(--on);display:flex;align-items:center;justify-content:center;margin:0 auto}
.ph{--err:#B3261E;--onerr:#FFFFFF}.ph.dark{--err:#F2B8B5;--onerr:#601410}
"""

def pbtn(icon, label, cls):
    return '<div class="bigb"><div class="big peb %s">%s</div>%s</div>' % (cls, ic(icon, 32), label)

def cb(icon, label, on=False, dis=False):
    return '<div class="cb%s%s"><div class="pb peb">%s</div>%s</div>' % (" on" if on else "", " dis" if dis else "", ic(icon, 24), label)

def who(W, name, number, st, big=None, cls="", label=None, demo=True):
    size = 144 if (big is None and W >= 360) else (96 if big is None else big)
    lab = '<div class="em">%s</div>' % label if label else ""
    d = '<div class="demo">Demo call</div>' if demo else ""
    sub = '<div class="num">%s</div>' % number if number else ""
    return '%s<div class="who">%s<h1>%s</h1>%s<div class="st %s">%s</div>%s</div>' % (d, lab, name, sub, cls, st, avatar(name, size))

def incoming(W, H, t):
    top = who(W, "Alex Demo", "+1 555 0100", "Incoming call", cls="q", big=(72 if W < 360 else None)) + ctx(W)
    small = '<div class="smalls">%s%s</div>' % (cb("ic_incall_silence_24", "Silence"), cb("baseline_message_24", "Message"))
    row = ('<div class="slrow"><div class="dec"><div class="c">%s</div>Decline</div>'
           '<div class="sl"><span>Slide to answer</span><i class="sh"></i><div class="th2">%s</div></div></div>') % (ic("ic_incall_end_24", 32), ic("ic_phone_call_24", 28))
    return status() + '<div class="callcol"><div style="width:100%%">%s</div><div class="lower" style="text-align:center">%s%s</div></div>' % (top, small, row)

def dialing(W, H, t):
    top = who(W, "Alex Demo", "+1 555 0100", "Calling\u2026", cls="q", demo=False, big=(96 if W < 360 else None))
    row1 = cb("ic_incall_mic_24", "Mute", dis=True) + cb("ic_dialpad_24", "Keypad", dis=True) + cb("ic_contacts_call_24", "Phone")
    row2 = cb("ic_contacts_add_24", "Add call", dis=True) + cb("ic_incall_pause_24", "Hold", dis=True) + cb("ic_incall_record_24", "Record", dis=True)
    low = '<div class="lower"><div class="tray"><div class="grid2">%s%s</div></div><div class="endb">%s</div></div>' % (row1, row2, ic("ic_incall_end_24", 32))
    return status() + '<div class="callcol"><div style="width:100%%">%s</div>%s</div>' % (top, low)

def headsup(W, H, t):
    card = ('<div class="hu"><div class="r">%s<div style="flex:1"><b>Alex Demo</b><small>Incoming call</small></div></div>'
            '<div class="bt"><div class="d">%s Decline</div><div class="a">%s Answer</div></div></div>') % (avatar("Alex Demo", 44), ic("ic_incall_end_24", 22), ic("ic_phone_call_24", 22))
    return status() + '<div style="position:absolute;top:300px;left:20px;right:20px;font:600 15px PJ;color:var(--muted)">In use: a compact banner, not full screen.<br>Locked or screen off: the call screen with the slide.</div>' + card

def returning(W, H, t):
    bar = '<div class="ret">%s<span>Return to call</span><b>03:12</b></div>' % ic("ic_phone_call_24", 24)
    body = '<div style="position:absolute;top:110px;left:20px;right:20px"><h1 style="font:800 32px PJ;margin:14px 0 6px">Home</h1><div class="ctx" style="text-align:left">Back or Home leaves the call running. One tap here, or on the green notification, comes back to it.</div></div>'
    return bar + body

def ctx(W):
    if W < 360:
        return ""
    return '<div class="ctx">Demo Studio &middot; Mobile<br>Last spoke 2 days ago</div><div class="chipm">%s Running late, see you at 6?</div>' % ic("baseline_message_24", 18)

def controls(muted=False, hold=False, spk=False, rec=False, third=None):
    row1 = cb("ic_incall_mic_off_24" if muted else "ic_incall_mic_24", "Unmute" if muted else "Mute", on=muted) + cb("ic_dialpad_24", "Keypad") + cb("ic_incall_speaker_24" if spk else "ic_contacts_call_24", "Speaker" if spk else "Phone", on=spk)
    r = cb("ic_incall_stop_24" if rec else "ic_incall_record_24", "Stop" if rec else "Record", on=rec).replace('class="cb', 'class="cb rec', 1)
    row2 = cb("ic_contacts_add_24", "Add call") + cb("ic_incall_play_24" if hold else "ic_incall_pause_24", "Resume" if hold else "Hold", on=hold) + r
    row3 = (cb(third[0], third[1]) + cb("ic_incall_swap_24", "Swap") + cb("baseline_message_24", "Message")) if third else ""
    return '<div class="tray"><div class="grid2">%s%s%s</div></div>' % (row1, row2, row3)

def ongoing(W, H, t, sheet="", em=None, held=False, merge=False, rec=False):
    top = who(W, "Alex Demo", "+1 555 0100", "03:12", label=em, big=(72 if W < 360 else (96 if rec else None))) + ctx(W)
    if rec:
        top += '<div class="recb"><i></i>Recording <em>00:12</em></div>'
    h = ('<div class="held"><div><b>Sam Demo</b><small>On hold</small></div><div class="sw">%s Swap</div></div>' % ic("ic_incall_swap_24", 20)) if held else ""
    third = ("ic_incall_merge_24", "Merge") if (merge or held) else None
    low = '<div class="lower">%s%s<div class="endb">%s</div></div>' % (h, controls(third=third, rec=rec), ic("ic_incall_end_24", 32))
    return status() + '<div class="callcol"><div style="width:100%%">%s</div>%s</div>%s' % (top, low, sheet)

def audio_sheet():
    rows = ('<div class="rr">%s<span>Phone</span></div><div class="rr sel">%s<span>Speaker</span>%s</div><div class="rr">%s<span>Bluetooth</span></div>' %
            (ic("ic_contacts_call_24", 24), ic("ic_incall_speaker_24", 24), ic("baseline_check_24", 24), ic("ic_incall_bluetooth_24", 24)))
    return '<div class="scrim"></div><div class="sheet"><div class="ov">Sound output</div>%s<div class="closeq">Close</div></div>' % rows

def keypad_sheet():
    keys = "".join('<div class="kk"><b>%s</b><small>%s</small></div>' % k for k in mocks.KEYS)
    return '<div class="scrim"></div><div class="sheet"><div class="ov">Keypad</div><div class="tn">4815</div><div class="kp3">%s</div><div class="closeq">Close</div></div>' % keys

def waiting(W, H, t):
    banner = ('<div class="wb"><div class="th">Call waiting</div><div class="tb"><b>Sam Demo</b><div class="pair2"><div class="a">Answer</div><div class="d">Decline</div></div></div></div>')
    top = banner + who(W, "Alex Demo", "+1 555 0100", "03:12", big=96 if W >= 360 else 72, demo=False)
    low = '<div class="lower">%s<div class="endb">%s</div></div>' % (controls(), ic("ic_incall_end_24", 32))
    return status() + '<div class="callcol"><div style="width:100%%;display:flex;flex-direction:column;gap:10px">%s</div>%s</div>' % (top, low)

def ended(W, H, t):
    top = who(W, "Alex Demo", "+1 555 0100", "Call ended 03:12", cls="q", big=96, demo=False)
    low = ('<div class="lower" style="text-align:center"><div class="sum"><b style="color:var(--acci)">Recording saved</b></div>'
           '<div class="pair3"><div class="a">Call back</div><div class="d">Message</div></div><div class="wide">Always record</div>'
           '<div class="closeq">Close</div></div>')
    return status() + '<div class="callcol"><div style="width:100%%">%s</div>%s</div>' % (top, low)

def rec_sheet():
    body = ('<div class="ov">Record this call?</div><b style="font:700 16px PJ">Recording uses your microphone, so the other person is only heard on speaker. Laws vary: tell them you\'re recording.</b>'
            '<div class="pair2"><div class="a">Allow recording</div><div class="d">Not now</div></div>')
    return '<div class="scrim"></div><div class="sheet">%s</div>' % body

def recordings(W, H, t):
    def row(n, title, sub, badge):
        return '<div class="rrow">%s<div class="tx"><div class="t1">%s</div><div class="t2">%s</div></div><span class="badge">%s</span></div>' % (avatar(n, 44), title, sub, badge)
    rows = row("Asha", "Asha (demo)", "Today 9:41 am &middot; 5:12 &middot; 2.3 MB", "Your side") + row("Landlord", "Rent agreement", "Sun 4:05 pm &middot; 1:35 &middot; 742 KB", "Both sides") + row("Unknown", "+91 98765 00003", "21 Nov &middot; 0:41 &middot; 322 KB", "Your side")
    bars = "".join('<i class="%s" style="height:%dpx"></i>' % ("p" if i < 22 else "", 12 + (i * 7) % 26) for i in range(52 if W >= 360 else 44))
    player = ('<div class="bar2"><div style="display:flex;justify-content:space-between"><div><b style="font:700 16px PJ">Asha (demo)</b><div class="ctx" style="text-align:left">Your microphone</div></div><span class="badge">1.5x</span></div>'
              '<div class="seek">%s</div><div class="playr peb">%s</div></div>' % (bars, ic("ic_incall_pause_24", 24)))
    return status() + '<div style="position:absolute;top:44px;left:0;right:0;padding:0 20px"><h1 style="font:800 32px PJ;margin:14px 0 6px">Recordings</h1><div class="ctx" style="text-align:left;margin-bottom:10px">3 recordings &middot; 3.3 MB &middot; only on this phone &middot; Demo data</div>%s</div>%s' % (rows, player)

mocks.SCREENS.update({
    "phone-incall-incoming": incoming,
    "phone-incall-ongoing": lambda W, H, t: ongoing(W, H, t, held=False),
    "phone-incall-audio": lambda W, H, t: ongoing(W, H, t, sheet=audio_sheet()),
    "phone-incall-keypad": lambda W, H, t: ongoing(W, H, t, sheet=keypad_sheet()),
    "phone-incall-waiting": waiting,
    "phone-incall-recording": lambda W, H, t: ongoing(W, H, t, rec=True),
    "phone-incall-record-consent": lambda W, H, t: ongoing(W, H, t, sheet=rec_sheet()),
    "phone-incall-ended": ended,
    "phone-incall-dialing": dialing,
    "phone-incall-headsup": headsup,
    "phone-return-to-call": returning,
    "phone-recordings": recordings,
})

if __name__ == "__main__":
    for n in ("phone-incall-incoming", "phone-incall-ongoing", "phone-incall-audio", "phone-incall-keypad", "phone-incall-waiting", "phone-incall-recording", "phone-incall-record-consent", "phone-incall-ended", "phone-incall-dialing", "phone-incall-headsup", "phone-return-to-call", "phone-recordings"):
        mocks.render(n); print("ok", n)
