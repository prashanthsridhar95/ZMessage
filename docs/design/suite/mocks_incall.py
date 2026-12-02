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
.endb{display:flex;align-items:center;justify-content:center;gap:8px;height:64px;border-radius:32px;background:var(--err);color:var(--onerr);font:700 16px PJ;width:100%%;margin-top:14px}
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
.ph{--err:#B3261E;--onerr:#FFFFFF}.ph.dark{--err:#F2B8B5;--onerr:#601410}
"""

def pbtn(icon, label, cls):
    return '<div class="bigb"><div class="big peb %s">%s</div>%s</div>' % (cls, ic(icon, 32), label)

def cb(icon, label, on=False, dis=False):
    return '<div class="cb%s%s"><div class="pb peb">%s</div>%s</div>' % (" on" if on else "", " dis" if dis else "", ic(icon, 24), label)

def who(W, name, number, st, big=None, cls="", label=None, demo=True):
    size = 144 if (big is None and W >= 360) else (96 if big is None else big)
    lab = '<div class="em">%s</div>' % label if label else ""
    d = '<div class="demo">Demo call: nothing is dialled</div>' if demo else ""
    sub = '<div class="num">%s</div>' % number if number else ""
    return '%s<div class="who">%s%s<h1>%s</h1>%s<div class="st %s">%s</div></div>' % (d, lab, avatar(name, size), name, sub, cls, st)

def incoming(W, H, t):
    top = who(W, "Alex Demo", "+1 555 0100", "Incoming call", cls="q")
    small = '<div class="smalls">%s%s</div>' % (cb("ic_incall_silence_24", "Silence"), cb("baseline_message_24", "Message"))
    big = '<div class="bigs">%s%s</div><div class="hint">Tap, or swipe up, to answer</div>' % (pbtn("ic_incall_end_24", "Decline", "red"), pbtn("ic_phone_call_24", "Answer", "acc"))
    return status() + '<div class="callcol"><div style="width:100%%">%s</div><div class="lower" style="text-align:center">%s%s</div></div>' % (top, small, big)

def controls(muted=False, hold=False, spk=False, third=("ic_contacts_add_24", "Contacts")):
    row1 = cb("ic_incall_mic_off_24" if muted else "ic_incall_mic_24", "Unmute" if muted else "Mute", on=muted) + cb("ic_dialpad_24", "Keypad") + cb("ic_incall_speaker_24" if spk else "ic_contacts_call_24", "Speaker" if spk else "Phone", on=spk)
    row2 = cb("ic_incall_play_24" if hold else "ic_incall_pause_24", "Resume" if hold else "Hold", on=hold) + cb("ic_contacts_add_24", "Add call") + cb(third[0], third[1])
    return '<div class="tray"><div class="grid2">%s%s</div></div>' % (row1, row2)

def ongoing(W, H, t, sheet="", em=None, held=False, merge=False):
    top = who(W, "Alex Demo", "+1 555 0100", "03:12", label=em)
    h = ('<div class="held"><div><b>Sam Demo</b><small>On hold</small></div><div class="sw">%s Swap</div></div>' % ic("ic_incall_swap_24", 20)) if held else ""
    third = ("ic_incall_merge_24", "Merge") if merge else ("baseline_group_24", "Contacts")
    low = '<div class="lower">%s%s<div class="endb">%s End call</div></div>' % (h, controls(third=third), ic("ic_incall_end_24", 28))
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
    low = '<div class="lower">%s<div class="endb">%s End call</div></div>' % (controls(), ic("ic_incall_end_24", 28))
    return status() + '<div class="callcol"><div style="width:100%%;display:flex;flex-direction:column;gap:10px">%s</div>%s</div>' % (top, low)

mocks.SCREENS.update({
    "phone-incall-incoming": incoming,
    "phone-incall-ongoing": lambda W, H, t: ongoing(W, H, t, held=False),
    "phone-incall-audio": lambda W, H, t: ongoing(W, H, t, sheet=audio_sheet()),
    "phone-incall-keypad": lambda W, H, t: ongoing(W, H, t, sheet=keypad_sheet()),
    "phone-incall-waiting": waiting,
})

if __name__ == "__main__":
    for n in ("phone-incall-incoming", "phone-incall-ongoing", "phone-incall-audio", "phone-incall-keypad", "phone-incall-waiting"):
        mocks.render(n); print("ok", n)
