#!/usr/bin/env python3
"""Zyke suite design mocks (docs/SUITE_DESIGN.md). Renders one PNG per screen with four panels:
light 360, dark 360, light 320, dark 320 (dp). Needs Google Chrome and Pillow.
Usage: python3 mocks.py [outdir]   (run from docs/design/suite; fonts and icons are read from app/src/main/res)."""
import os, re, subprocess, sys, math, html
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
RES = HERE.parents[2] / "app/src/main/res"
OUT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else HERE
SCALE = 1.25
N = 3.5  # superellipse exponent of the pebble

# ---- palette (mirrors presentation/theme/SuitePalette.kt) ---------------------------------------
ACC = {  # (light base, light on, dark base, dark on)
    "phone": ("#1B6D3A", "#FFFFFF", "#86D8A0", "#00391B"),
    "contacts": ("#6650A4", "#FFFFFF", "#CFBCFF", "#381E72"),
    "calendar": ("#B8590A", "#FFFFFF", "#FFB77C", "#4E2600"),
    "message": ("#1F63A4", "#FFFFFF", "#9FCAFF", "#00325B"),
}
def mix(a, b, t):
    pa = [int(a[i:i+2], 16) for i in (1, 3, 5)]; pb = [int(b[i:i+2], 16) for i in (1, 3, 5)]
    return "#%02X%02X%02X" % tuple(round(x + (y - x) * t) for x, y in zip(pa, pb))

def theme(app, dark):
    lb, lo, db, do = ACC[app]
    if not dark:
        paper, ink, muted = "#FBF8F1", "#1D1A14", "#6B6458"
        acc, on = lb, lo
        acci = mix(lb, "#000000", 0.18)
        tray = mix(paper, lb, 0.07); wash = mix(paper, lb, 0.12); wash2 = mix(paper, lb, 0.2)
        key = mix(paper, lb, 0.12); keytop = mix(key, "#FFFFFF", 0.5)
    else:
        paper, ink, muted = "#15120D", "#F4EEE2", "#A89F8F"
        acc, on = db, do
        acci = db
        tray = mix(paper, db, 0.10); wash = mix(paper, db, 0.16); wash2 = mix(paper, db, 0.26)
        key = mix(mix(paper, ink, 0.09), db, 0.07); keytop = mix(key, ink, 0.07)
    red = "#B3261E" if not dark else "#FF8A80"
    hair = mix(paper, ink, 0.12)
    return dict(paper=paper, ink=ink, muted=muted, acc=acc, on=on, acci=acci,
                tray=tray, wash=wash, wash2=wash2, key=key, keytop=keytop, red=red, hair=hair, dark=dark)

def css_vars(t):
    return ";".join("--%s:%s" % (k, v) for k, v in t.items() if k != "dark")

# ---- shapes and icons ---------------------------------------------------------------------------
def squircle(n=N, pts=72):
    out = []
    for i in range(pts):
        a = 2 * math.pi * i / pts
        c, s = math.cos(a), math.sin(a)
        x = 50 + 50 * math.copysign(abs(c) ** (2 / n), c); y = 50 + 50 * math.copysign(abs(s) ** (2 / n), s)
        out.append("%.2f,%.2f" % (x, y))
    return "M" + " L".join(out) + "Z"
MASK = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 100 100' preserveAspectRatio='none'><path d='%s'/></svg>\")" % squircle()

_icons = {}
def ic(name, size=24, color="currentColor"):
    if name not in _icons:
        x = (RES / "drawable" / (name + ".xml")).read_text()
        d = re.findall(r'android:pathData="([^"]+)"', x)
        _icons[name] = ("".join('<path d="%s" fill-rule="%s"/>' % (p, "evenodd" if "evenOdd" in x else "nonzero") for p in d))
    return '<svg width="%s" height="%s" viewBox="0 0 24 24" fill="%s" style="flex:none">%s</svg>' % (size, size, color, _icons[name])

def avatar(name, size=44, photo=False):
    idx = sum(ord(c) for c in name.lower()) % 8
    if photo:
        return '<div class="av peb ph0" style="width:%dpx;height:%dpx;font-size:%dpx">%s</div>' % (size, size, size * 0.14, name.split()[0].upper()[:7])
    return '<div class="av peb" style="width:%dpx;height:%dpx;--h:%d;font-size:%dpx">%s</div>' % (
        size, size, idx * 45 + 10, size * 0.36, "".join(w[0] for w in name.split()[:2]).upper())

# ---- parts ---------------------------------------------------------------------------------------
def status():
    return ('<div class="status"><span>9:41</span><span class="sicons">%s</span></div>' %
            '<i></i><i></i><b></b>')

def bar(items, active, fab=None, badges=None):
    """Zyke Message's bottom bar (Material navigation bar under a hairline): the indicator pill holds the filled glyph, labels under every item."""
    parts = []
    for i, (icon, label) in enumerate(items):
        badge = (badges or {}).get(i)
        bd = '<u class="bd">%s</u>' % badge if badge else ""
        parts.append('<div class="bi%s"><div class="pill">%s%s</div><span>%s</span></div>' % (" on" if i == active else "", ic(icon, 24), bd, label))
    f = ""
    if fab:
        f = '<div class="fab">%s<span>%s</span></div>' % (ic("ic_contacts_add_24", 22), fab)
    return f + '<div class="bar">%s</div>' % "".join(parts)

def topbar(title, sub=None, actions=(), two=None):
    t = html.escape(title)
    if two: t += ' <em>%s</em>' % two
    s = '<div class="sub">%s</div>' % sub if sub else ""
    a = "".join('<div class="ib">%s</div>' % ic(i, 22) for i in actions)
    return '<div class="top"><div><h1>%s</h1>%s</div><div class="acts">%s</div></div>' % (t, s, a)

def chip(label, on=False, icon=None, badge=None):
    b = '<u>%s</u>' % badge if badge else ""
    i = ic(icon, 16) if icon else ""
    return '<div class="chip%s">%s%s%s</div>' % (" on" if on else "", i, label, b)

def tray(title, body, cls=""):
    h = '<div class="trayh">%s</div>' % title if title else ""
    return '<div class="tray %s">%s%s</div>' % (cls, h, body)

# ---- Phone ---------------------------------------------------------------------------------------
TABS = [("ic_suite_person_24", "Home"), ("ic_dialpad_24", "Dialer"), ("ic_history_24", "History")]
KEYS = [("1", ""), ("2", "ABC"), ("3", "DEF"), ("4", "GHI"), ("5", "JKL"), ("6", "MNO"), ("7", "PQRS"), ("8", "TUV"), ("9", "WXYZ"), ("*", ""), ("0", "+"), ("#", "")]

def sugrow(name, number, hl="", sub=None):
    """A light list row: no card, a hairline between rows. Named: name over number. Nobody's: the number over Unknown or the time of the last call."""
    def mark(t):
        if hl and hl in t:
            i = t.index(hl); return '%s<mark>%s</mark>%s' % (t[:i], hl, t[i + len(hl):])
        return t
    end = '<div class="ib mu">%s</div>' % ic("baseline_person_24" if name else "ic_person_add_24", 22)
    if name:
        return '<div class="pr">%s<div class="rt"><b>%s</b><small>%s</small></div>%s</div>' % (avatar(name, 44), name, mark(number), end)
    return '<div class="pr">%s<div class="rt"><b>%s</b><small>%s</small></div>%s</div>' % (avatar("+", 44), mark(number), sub or "Unknown", end)

def actrow(icon, label):
    return '<div class="pr ar"><div class="ab">%s</div><div class="rt"><b>%s</b></div></div>' % (ic(icon, 24), label)

def phone_keypad(W, H, typed, hidden=False, paste=False):
    """Phone's dialer like a phone's own: suggestions on top, the compact keypad panel below with the number always showing and a big Call; no country chip."""
    if typed:
        rows = (actrow("ic_person_add_24", "Add to contacts") + actrow("ic_suite_sms_24", "Send message") + '<div class="sh">Matching</div>' +
                sugrow("Asha Rao", "+91 98765 43210", "98765 4") + sugrow("Ashok Kumar", "+91 98765 40021", "98765 4") +
                sugrow(None, "+91 98765 40999", "98765 4", "9:41 am") + sugrow("Asha Electricals", "+91 98765 49000", "98765 4"))
        digits = '<div class="knum">98765 4</div>'
    else:
        rows = ('<div class="sh">Suggested</div>' + sugrow("Papu", "+91 87789 48123") + sugrow("Amma", "+91 96774 84215") + sugrow("Meera Nair", "+91 90036 13030") +
                '<div class="sh">Recents</div>' + sugrow("Aadidev Garage", "+91 90036 13031") + sugrow("Kiran Rao", "+91 98430 11221") +
                sugrow(None, "+91 44 4000 1000", "", "Yesterday") + sugrow(None, "+91 99620 71234", "", "Unknown"))
        digits = '<div class="knum hint">Enter number</div>'
    keys = "".join('<div class="kk"><b>%s</b><small>%s</small></div>' % k for k in KEYS)
    disp = '<div class="kdisp">%s%s<div class="ib%s">%s</div></div>' % ('<div class="paste">Paste</div>' if (paste and not typed) else "", digits, "" if typed else " mu", ic("ic_backspace_24", 24))
    call = '<div class="kcall"><div class="wa">%s WhatsApp</div><div class="btn p%s">%s Call</div></div>' % (ic("ic_suite_chat_call_24", 20), "" if typed else " dis", ic("ic_contacts_call_24", 26))
    panel = '<div class="kpanel"><div class="handle"><i></i></div>%s<div class="kgrid">%s</div>%s</div>' % (disp, keys, call)
    inner = '<div class="ksug">%s</div>' % rows
    fab = ""
    if hidden:
        panel = ""
        fab = '<div class="fab round">%s</div>' % ic("ic_dialpad_24", 24)
    return (status() + '<div class="col kp">%s%s</div>' % (inner, panel) + fab +
            bar(TABS, 1, badges={2: 2}))

def row(av, title, cap, trail="", miss=False, dir_icon=None):
    d = ic(dir_icon, 14) if dir_icon else ""
    return ('<div class="row">%s<div class="rt"><b%s>%s</b><small>%s%s</small></div>%s</div>' %
            (av, ' class="miss"' if miss else "", title, d, cap, trail))

def phone_history(W, H):
    call = '<div class="ib acc">%s</div>' % ic("ic_contacts_call_24", 22)
    def act(icon, label):
        return '<div class="chip wash">%s%s</div>' % (ic(icon, 16), label)
    opened = ('<div class="acts4">%s%s%s%s%s</div>' % (act("ic_contacts_call_24", "Call"), act("ic_suite_chat_call_24", "WhatsApp"), act("ic_suite_sms_24", "Message"),
                                                      act("ic_history_24", "Info"), act("ic_delete_24", "Delete")))
    swiped = ('<div class="swp"><div class="rev">%s Call</div>%s</div>' %
              (ic("ic_contacts_call_24", 22), row(avatar("Aadidev Garage", 44), "Aadidev Garage (3)", " Mobile · 8:15 am", call, miss=True, dir_icon="ic_phone_missed_24")))
    today = "".join([
        row(avatar("Asha Rao", 44), "Asha Rao", " Mobile · 9:41 am · 2 min", call, dir_icon="ic_phone_received_24") + opened,
        swiped,
        row(avatar("+91 90036 13030", 44), "+91 90036 13030", " Unknown · 7:02 am · 48 s", call, dir_icon="ic_phone_made_24")])
    yday = "".join([
        row(avatar("Meera Nair", 44), "Meera Nair", " Work · 6:20 pm · 12 min", call, dir_icon="ic_phone_made_24"),
        row(avatar("Dev Patel", 44), "Dev Patel", " Mobile · 1:05 pm", call, dir_icon="ic_phone_received_24")])
    chips = '<div class="chips fit">%s%s%s%s</div>' % (chip("All", True), chip("Missed", badge="2"), chip("Outgoing"), chip("Incoming"))
    body = (topbar("History", "14 calls, 2 missed", ["ic_search_24", "ic_delete_24", "ic_more_vert_24"]) + chips +
            '<div class="dayh">Today</div>' + tray("", today) + '<div class="dayh">Yesterday</div>' + tray("", yday))
    return status() + '<div class="col scroll">%s</div>' % body + bar(TABS, 2, badges={2: 2})

def phone_home(W, H):
    call = '<div class="ib acc">%s</div>' % ic("ic_contacts_call_24", 22)
    close = '<div class="ib mu">%s</div>' % ic("baseline_close_24", 20)
    back = "".join([
        row(avatar("Aadidev Garage", 44), "Aadidev Garage", " 3 missed · 8:15 am", call + close, miss=True, dir_icon="ic_phone_missed_24"),
        row(avatar("Kiran Rao", 44), "Kiran Rao", " Missed · Yesterday", call + close, miss=True, dir_icon="ic_phone_missed_24")])
    tiles = "".join('<div class="ft">%s<b>%s</b><small>%s</small></div>' % (avatar(n, 72 if W >= 360 else 64), n, c) for n, c in
                    [("Amma", "Mobile"), ("Dev", "Mobile"), ("Meera", "Work"), ("Garage", "Mobile"), ("Vik", "Home"), ("Priya", "Mobile")])
    freq = "".join([row(avatar("Kiran Rao", 44), "Kiran Rao", " 12 calls", call), row(avatar("Office Desk", 44), "Office Desk", " 9 calls", call)])
    body = (topbar("Phone", "2 to call back", ["ic_suite_person_24", "ic_more_vert_24"]) +
            '<div class="search">%s Search people or calls</div>' % ic("ic_search_24", 22) +
            tray("Call back", back) + '<div class="dayh">Favourites</div><div class="grid3">%s</div>' % tiles +
            tray("Often called", freq))
    return status() + '<div class="col scroll">%s</div>' % body + bar(TABS, 0, badges={2: 2})

# ---- Contacts ------------------------------------------------------------------------------------
NAMES = [("A", [("Aadidev Garage", "+91 90036 13030", True), ("Aamir Wani Srinagar", "+91 96224 49004", False), ("Abhijay Jayaram", "+91 95005 54408", False), ("Abrar Kashmir Driver", "+91 70062 90431", False)]),
         ("B", [("Bala Electricals", "+91 98430 22110", False), ("Bhavna Iyer", "+91 99620 71234", False)])]

def contacts_tabs(i):
    return bar([("baseline_person_24", "Contacts"), ("ic_star_24", "Favourites"), ("baseline_group_24", "Groups")], i, fab="New contact" if i == 0 else None)

def contacts_list(W, H):
    favs = '<div class="fvrow pad20">%s</div>' % "".join('<div class="fv">%s<small>%s</small></div>' % (avatar(n, 52), n) for n in ["Amma", "Dev", "Meera", "Garage", "Vik"][: (4 if W < 360 else 5)])
    rows = ""
    for letter, people in NAMES:
        rows += '<div class="letter"><span class="peb">%s</span></div>' % letter
        rows += tray("", "".join(row(avatar(n, 44, photo=p), n, " " + num) for n, num, p in people))
    rail = '<div class="rail">%s</div>' % "".join("<i>%s</i>" % c for c in "ABCDEFGHIJKLMNO#")
    body = (topbar("Contacts", "1,248 people", ["ic_more_vert_24"]) +
            '<div class="chips">%s</div>' % chip("All accounts", True, "baseline_group_24") +
            '<div class="search peb2">%s Search names, numbers, emails</div>' % ic("ic_search_24", 20) +
            '<div class="dayh">Favourites</div>' + favs + rows)
    return status() + '<div class="col scroll">%s</div>%s' % (body, rail) + contacts_tabs(0)

def contact_detail(W, H):
    big = 96 if W >= 360 else 84
    head = ('<div class="chead"><div class="hb"><div class="ib">%s</div><div class="acts"><div class="ib">%s</div><div class="ib">%s</div><div class="ib">%s</div></div></div>'
            '<div class="hero">%s<h2>Aadidev Garage</h2><small>AADIDEV BIKE</small></div></div>' %
            (ic("baseline_arrow_back_24", 22), ic("ic_contacts_star_outline_24", 22), ic("ic_edit_24", 22), ic("ic_more_vert_24", 22), avatar("Aadidev Garage", big, photo=True)))
    pair = '<div class="pair"><div class="btn p">%s Call</div><div class="btn s">%s WhatsApp</div></div>' % (ic("ic_contacts_call_24", 22), ic("ic_suite_chat_call_24", 22))
    num = ('<div class="num2"><b>+91 90036 13030</b><small>Mobile · default</small></div>'
           '<div class="acts3"><div class="chip on">%s Call</div><div class="chip">%s SMS</div><div class="chip">%s WhatsApp</div></div>' %
           (ic("ic_contacts_call_24", 16), ic("ic_suite_sms_24", 16), ic("ic_suite_chat_call_24", 16)))
    about = (row(ic("ic_contacts_business_24", 22), "AADIDEV BIKE", " Organisation") +
             row(ic("ic_place_24", 22), "C1 Aeg Building, VK Rd, Peelamedu, Coimbatore 641004", " Home"))
    rec = row(ic("ic_suite_sms_24", 22), "Messages with Aadidev Garage", "")
    saved = ('<div class="saved"><div><small>Saved in</small><b>hello@prashanthsridhar.com</b></div><div class="chip">+3 apps %s</div></div>' % ic("baseline_chevron_right_24", 16))
    body = head + '<div class="pad20">' + pair + '</div>' + tray("Phone", num) + tray("About", about) + tray("Recent", rec) + saved + '<div class="del">Delete contact</div>'
    return status() + '<div class="col scroll nopad">%s</div>' % body

# ---- Calendar ------------------------------------------------------------------------------------
EV = {"work": "#3B7DD8", "bill": "#D68A00", "home": "#2E9E6B", "fun": "#C2478A", "gold": "#8E6AD8"}
def evc(dark, k):
    c = EV[k]
    return mix(c, "#FFFFFF", 0.25) if dark else c

def month_events():
    return {2: [("Dentist", "work")], 4: [("Rent due", "bill"), ("Review", "work")], 5: [("Priya's birthday", "fun")], 6: [("Brunch", "home")],
            11: [("Offsite", "work"), ("Offsite d2", "work"), ("Gym", "home")], 18: [("Board call", "work")], 23: [("Leave", "home")], 24: [("Christmas Eve", "home")],
            25: [("Christmas", "home"), ("Dinner", "fun")], 1: [("Standup", "work"), ("Electricity", "bill")], 29: [("Flight", "work")], 30: [("Flight", "work")]}

def cal_bar(i, fab=True):
    return bar([("ic_suite_month_24", "Month"), ("ic_suite_week_24", "Week"), ("ic_suite_day_24", "Day"), ("ic_suite_agenda_24", "Agenda")], i, fab="Event" if fab else None)

def calendar_month(W, H, t):
    dark = t["dark"]
    # December 2026: Sunday first; grid starts Sun 29 Nov
    days = [(29 + i) if i < 2 else (i - 1) for i in range(5 * 7)]
    # i=0..1 -> 29,30 Nov ; i=2..32 -> 1..31 ; i=33,34 -> 1,2 Jan
    cells = []
    for i in range(35):
        if i < 2: d, inm = 29 + i, False
        elif i < 33: d, inm = i - 1, True
        else: d, inm = i - 32, False
        cells.append((d, inm, i))
    ev = month_events()
    lw = W - 0
    panel = 230 if H >= 700 else 214
    head = 28 + 70 + 28
    grid_h = H - head - panel - 80
    rh = grid_h / 5
    maxe = 3 if rh >= 96 else (2 if rh >= 62 else 1)
    out = ""
    for d, inm, i in cells:
        es = ev.get(d, []) if (inm or d in (29, 30) and not inm and i < 2) else ev.get(d, []) if False else (ev.get(d, []) if inm else ([] if i >= 33 else ev.get(d, [])))
        if not inm and i >= 33 and d == 1: es = [("New Year", "gold")]
        today = inm and d == 1
        lines = "".join('<div class="el" style="--c:%s">%s</div>' % (evc(dark, k), html.escape(n)) for n, k in (es[:maxe] if len(es) <= maxe else es[:maxe - 1]))
        more = '<div class="more">+%d more</div>' % (len(es) - maxe + 1) if len(es) > maxe else ""
        out += ('<div class="cell%s%s%s"><span class="dn%s">%s</span>%s%s</div>' %
                (" out" if not inm else "", " has" if es else "", " sel" if today else "", " today" if today else "", d, lines, more))
    wk = "".join("<i>%s</i>" % c for c in "SMTWTFS")
    top = ('<div class="top"><div><h1>December</h1><div class="sub y">2026</div></div><div class="acts"><div class="ib todayb"><span class="peb">1</span></div><div class="ib">%s</div><div class="ib">%s</div></div></div>' %
           (ic("ic_search_24", 22), ic("ic_tune_24", 22)))
    grid = '<div class="wk">%s</div><div class="mgrid" style="height:%dpx;grid-template-rows:repeat(5,1fr)">%s</div>' % (wk, grid_h, out)
    ag = ('<div class="panel" style="height:%dpx"><div class="phd"><div><b>Tue 1 Dec</b><small>Today · 2 things</small></div><div class="chip on">%s Add</div></div>'
          '<div class="ev"><span class="tm">9:30</span><i style="--c:%s"></i><div><b>Standup</b><small>Work · Room 4</small></div></div>'
          '<div class="ev"><span class="tm">12:00</span><i style="--c:%s"></i><div><b>Electricity bill due</b><small>Bills · from Zyke Message</small></div></div>'
          '</div>' % (panel, ic("ic_contacts_add_24", 16), evc(dark, "work"), evc(dark, "bill")))
    return status() + top + grid + ag + cal_bar(0, fab=False)

def calendar_week(W, H, t):
    dark = t["dark"]
    hours = 9
    hh = 46 if H >= 700 else 38
    days = "".join('<div class="wd%s"><small>%s</small><span class="%s">%d</span></div>' % (" t" if d == 1 else "", n, "peb today" if d == 1 else "", d)
                   for n, d in zip("SMTWTFS", range(29 - 0, 36)))
    days = "".join('<div class="wd"><small>%s</small><span class="%s">%s</span></div>' % (n, "peb today" if lab == 1 else "", lab) for n, lab in zip("SMTWTFS", [29, 30, 1, 2, 3, 4, 5]))
    # fix: show Tue 1 as today, week Sun 29 Nov .. Sat 5 Dec
    ticks = "".join('<div class="hl" style="top:%dpx"><small>%d:00</small></div>' % (i * hh, 8 + i) for i in range(hours))
    colw = (W - 40 - 34) / 7
    def block(col, start, dur, title, k):
        return ('<div class="blk" style="left:%.1fpx;width:%.1fpx;top:%.1fpx;height:%.1fpx;--c:%s"><b>%s</b></div>' %
                (34 + col * colw + 1, colw - 2, (start - 8) * hh, dur * hh - 2, evc(dark, k), html.escape(title)))
    blks = (block(2, 9.5, 0.75, "Standup", "work") + block(2, 12, 0.5, "Bill", "bill") + block(3, 10, 1.5, "Dentist", "work") + block(5, 14, 2, "Offsite", "work") + block(1, 11, 1, "Gym", "home") +
            block(4, 9, 1, "Review", "work"))
    ghost = '<div class="blk ghost" style="left:%.1fpx;width:%.1fpx;top:%.1fpx;height:%.1fpx"><b>New event</b><small>1:15 - 2:30 PM</small></div>' % (34 + 4 * colw + 1, colw - 2, (13.25 - 8) * hh, 1.25 * hh)
    blks += ghost
    now = '<div class="now" style="top:%.1fpx"></div>' % ((10.4 - 8) * hh)
    top = topbar("29 Nov – 5 Dec", "2026 · week 49", ["ic_search_24", "ic_tune_24"])
    body = ('<div class="wdays">%s</div><div class="allday"><small>All day</small><div class="chip">Priya\'s birthday</div></div>'
            '<div class="tg" style="height:%dpx">%s%s%s</div>' % (days, hours * hh, ticks, blks, now))
    return status() + '<div class="col scroll nopad">%s<div class="pad20">%s</div></div>' % (top, body) + cal_bar(1)

def calendar_day(W, H, t):
    dark = t["dark"]
    hh = 56 if H >= 700 else 48
    ticks = "".join('<div class="hl" style="top:%dpx"><small>%d:00</small></div>' % (i * hh, 8 + i) for i in range(8))
    def blk(start, dur, title, cap, k):
        return ('<div class="blk wide" style="top:%.1fpx;height:%.1fpx;--c:%s"><b>%s</b><small>%s</small></div>' % ((start - 8) * hh, dur * hh - 3, evc(dark, k), title, cap))
    body = blk(9.5, 0.75, "Standup", "Work · Room 4", "work") + blk(12, 0.75, "Electricity bill due", "Bills · from Zyke Message", "bill") + blk(14, 1.5, "Design review", "Work · Meet", "work")
    now = '<div class="now" style="top:%.1fpx"></div>' % ((10.4 - 8) * hh)
    top = topbar("Tue 1 Dec", "Today · 3 things", ["ic_search_24", "ic_tune_24"])
    return (status() + '<div class="col scroll nopad">' + top + '<div class="pad20"><div class="allday"><small>All day</small><div class="chip">Christmas countdown: 24 days</div></div>'
            '<div class="tg" style="height:%dpx">%s%s%s</div></div></div>' % (8 * hh, ticks, body, now)) + cal_bar(2)

def calendar_agenda(W, H, t):
    dark = t["dark"]
    def day(num, wd, events, today=False):
        evs = "".join('<div class="ev"><span class="tm">%s</span><i style="--c:%s"></i><div><b>%s</b><small>%s</small></div></div>' % (tm, evc(dark, k), n, c) for tm, n, c, k in events)
        return ('<div class="ag"><div class="dbadge%s peb"><b>%s</b><small>%s</small></div>%s</div>' % (" today" if today else "", num, wd, tray("", evs)))
    body = (day(1, "TUE", [("9:30", "Standup", "Work · Room 4", "work"), ("12:00", "Electricity bill due", "Bills", "bill")], True) +
            day(2, "WED", [("10:00", "Dentist", "Personal", "work")]) +
            day(4, "FRI", [("All day", "Rent due", "Bills", "bill"), ("16:00", "Review", "Work", "work")]) +
            day(5, "SAT", [("All day", "Priya's birthday", "Contacts", "fun")]))
    return status() + '<div class="col scroll nopad">' + topbar("Agenda", "Next 30 days", ["ic_search_24", "ic_tune_24"]) + '<div class="pad20">%s</div></div>' % body + cal_bar(3)

def calendar_detail(W, H, t):
    dark = t["dark"]
    body = ('<div class="pad20"><div class="hero" style="--c:%s"><i></i><div><h2>Design review</h2><div class="when">Wed 2 Dec, 3:00 - 4:00 PM</div><small>Repeats every week on Wednesday</small></div></div>'
            '<div class="btnbig">Join Google Meet</div>'
            + tray("Going?", '<div class="chips"><span class="chip on">Yes</span><span class="chip">Maybe</span><span class="chip">No</span></div>')
            + tray("Location", '<b>Room 4, Bengaluru</b><div class="chips"><span class="chip on">%s Open in maps</span><span class="chip">Copy</span></div>' % ic("ic_place_24", 16))
            + tray("Reminders", '<div class="chips"><span class="chip on">10 minutes before</span><span class="chip">+ 30 minutes</span><span class="chip">+ 1 hour</span></div>')
            + tray("Guests", '<b>3 guests: 2 yes, 1 no reply</b><small>Asha Rao, organiser</small><small>Dev Patel</small>')
            + '<div class="chips"><span class="chip">Share</span><span class="chip">Duplicate</span></div></div>' % ())
    return status() + '<div class="col scroll nopad">' + topbar("Event", None, ["ic_more_vert_24"]) + body + '</div>'

def calendar_form(W, H, t):
    body = ('<div class="pad20"><div class="field"><small>Quick add</small><b>Lunch tomorrow 1pm at Cafe</b></div>'
            '<div class="chips"><span class="chip on">Wed 2 Dec</span><span class="chip on">1:00 PM</span><span class="chip on">at Cafe</span></div>'
            '<div class="field big"><small>Title</small><b>Lunch</b></div>'
            + tray("When", '<div class="row2"><span>All-day</span><span class="sw"></span></div><div class="row2"><span>Starts</span><b>Wed 2 Dec, 1:00 PM</b></div><div class="row2"><span>Ends</span><b>Wed 2 Dec, 2:00 PM</b></div>')
            + tray("Repeat and reminders", '<div class="row2"><span>Repeat</span><b>Does not repeat</b></div><div class="row2"><span>Reminder</span><b>30 minutes before</b></div>')
            + tray("More", '<div class="chips"><span class="chip on">Busy</span><span class="chip">Free</span></div><div class="swatches"><i style="--c:#D50000"></i><i style="--c:#F6BF26"></i><i style="--c:#33B679"></i><i style="--c:#039BE5"></i><i style="--c:#8E24AA"></i></div>')
            + '</div>')
    return status() + '<div class="col scroll nopad">' + topbar("New event", None, []) + body + '</div><div class="savebar"><div class="btnbig">Save</div></div>'

# ---- page ----------------------------------------------------------------------------------------
CSS = """
@font-face{font-family:PJ;src:url(%(r)s/font/plus_jakarta_sans_regular.ttf);font-weight:400}
@font-face{font-family:PJ;src:url(%(r)s/font/plus_jakarta_sans_medium.ttf);font-weight:500 600}
@font-face{font-family:PJ;src:url(%(r)s/font/plus_jakarta_sans_bold.ttf);font-weight:700 800}
*{box-sizing:border-box;margin:0;padding:0}
body{background:#8c867b;font-family:PJ,sans-serif;display:flex;gap:28px;padding:24px;align-items:flex-start}
.cell0{flex:none}
.lab{color:#fff;font:600 13px PJ;margin-top:8px;text-align:center}
.ph{position:relative;overflow:hidden;border-radius:30px;background:var(--paper);color:var(--ink);font-size:14px}
.peb{-webkit-mask:%(m)s center/100%% 100%% no-repeat;mask:%(m)s center/100%% 100%% no-repeat}
.status{position:absolute;top:0;left:0;right:0;height:28px;padding:6px 22px 0;display:flex;justify-content:space-between;font:600 12px PJ;z-index:5}
.sicons{display:flex;gap:4px;align-items:center}.sicons i{width:12px;height:8px;border-radius:2px;background:var(--ink);opacity:.8}.sicons b{width:18px;height:9px;border-radius:3px;background:var(--ink);opacity:.8}
.col{position:absolute;top:28px;left:0;right:0;bottom:0;padding:0 20px;display:flex;flex-direction:column;gap:8px;overflow:hidden}
.ph.hasbar .col{bottom:80px}.col.scroll{padding-bottom:20px;gap:0}.col.scroll>*{flex:none}.col.nopad .top{margin:0}.w320 .top h1{font-size:24px}.w320 .acts{margin-right:-14px}.top h1{white-space:nowrap}.ph>.top{margin-top:28px}.col.nopad{padding:0}
.pad20{padding:0 20px}
.top{display:flex;justify-content:space-between;align-items:flex-end;padding:8px 20px 8px;margin:0 -20px;min-height:56px;position:relative}
.top h1{font:800 32px/1.1 PJ;letter-spacing:-.5px}.top h1 em{font-style:normal;font-weight:400;color:var(--acci)}
.sub.y{font:600 15px PJ;color:var(--acci)}.sub{font:500 13px PJ;color:var(--muted);margin-top:2px}
.acts{display:flex;gap:2px;margin-right:-10px}
.ib{width:48px;height:48px;border-radius:24px;display:flex;align-items:center;justify-content:center;color:var(--ink)}
.ib.acc{color:var(--acci)}
.todayb span{width:30px;height:30px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center;font:800 13px PJ}
.chips{display:flex;gap:8px;padding:6px 0 10px}
.chip{display:inline-flex;align-items:center;gap:6px;height:36px;padding:0 14px;border-radius:18px;background:var(--tray);font:600 13px PJ;color:var(--ink);white-space:nowrap}
.chip.on{background:var(--wash2);color:var(--acci)}
.chip u{text-decoration:none;background:var(--acc);color:var(--on);font:800 10px PJ;border-radius:9px;padding:1px 6px}
.av{background:hsl(var(--h) 55%% 82%%);color:hsl(var(--h) 60%% 22%%);display:flex;align-items:center;justify-content:center;font-weight:700;flex:none}
.av.ph0{background:#14100e;color:#c8402f;letter-spacing:.5px}.dark .av{background:hsl(var(--h) 30%% 24%%);color:hsl(var(--h) 60%% 88%%)}
.fvrow{display:flex;gap:14px;overflow:hidden}.fvrow.pad20{padding:0 20px}
.fv{display:flex;flex-direction:column;align-items:center;gap:4px;width:56px}.fv small{font:600 11px PJ;color:var(--muted)}
.col.kp{padding:0;gap:0}.ksug{flex:1;min-height:0;overflow:hidden;padding:16px 20px 0}
.sh{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--acci);padding:0 8px 8px}
.pr{display:flex;align-items:center;gap:12px;min-height:64px;padding:0 0 0 4px}.pr+.pr{border-top:1px solid var(--hair)}
.pr mark{background:none;color:var(--acci);font-weight:800}.ib.mu{color:var(--muted)}
.ksug .sh{padding:12px 4px 4px}
.kpanel{flex:none;background:var(--tray);border-radius:24px 24px 0 0;padding:0 12px 12px;display:flex;flex-direction:column;gap:8px;border-top:1px solid var(--hair)}
.handle{height:36px;display:flex;align-items:center;justify-content:center}.handle i{width:36px;height:4px;border-radius:2px;background:var(--muted);opacity:.4}
.ar .ab{width:44px;height:44px;border-radius:22px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center;margin-left:4px;flex:none}.ar b{font-weight:600}
.fab.round{width:56px;height:56px;padding:0;justify-content:center;border-radius:28px}
.kact{display:flex;gap:8px;justify-content:center}.kact .chip{background:var(--wash2)}
.kdisp{position:relative;display:flex;align-items:center;justify-content:center;padding:0 52px;min-height:56px}.kdisp .ib{position:absolute;right:0;top:4px}
.cc{display:flex;align-items:center;height:36px;padding:0 8px 0 10px;border-radius:18px;background:var(--wash);font:700 13px PJ;gap:2px;flex:none}
.knum{text-align:center;white-space:nowrap;font:600 34px PJ;font-variant-numeric:tabular-nums;min-width:0}.knum.hint{font:500 18px PJ;color:var(--muted)}
.paste{position:absolute;left:0;top:14px;font:700 13px PJ;color:var(--acci);padding:0 6px}
.kgrid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}
.kk{height:56px;border-radius:28px;background:var(--wash2);display:flex;flex-direction:column;align-items:center;justify-content:center}
.kk b{font:600 24px/1 PJ;font-variant-numeric:tabular-nums}.kk small{font:700 11px PJ;letter-spacing:1.5px;color:var(--muted);height:12px;margin-top:2px}
.w320 .kk{height:48px}
.kcall{display:flex;gap:8px;align-items:center}.kcall .btn{height:60px;flex:1.3;font-size:18px}.kcall .dis{opacity:.5}
.wa{display:flex;align-items:center;justify-content:center;gap:6px;height:48px;padding:0 12px;border-radius:24px;background:var(--wash2);color:var(--acci);font:700 13px PJ;flex:none}
.tog{width:56px;height:56px;border-radius:28px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center;flex:none}
.pair{display:flex;gap:10px;height:56px}.pair.dis{opacity:.5}
.btn{flex:1;display:flex;align-items:center;justify-content:center;gap:8px;border-radius:28px;font:700 16px PJ}
.btn.p{background:var(--acc);color:var(--on)}.btn.s{background:var(--wash2);color:var(--acci)}
.slim{height:48px;display:flex;gap:8px}.slim div{flex:1;display:flex;align-items:center;justify-content:center;gap:6px;font:600 13px PJ;color:var(--acci)}
.slim.hintrow{align-items:center;justify-content:center;font:500 12px PJ;color:var(--muted)}
.bar{position:absolute;left:0;right:0;bottom:0;height:80px;background:var(--paper);display:flex;padding:12px 8px 16px;z-index:6}
.bar:before{content:"";position:absolute;left:8px;right:8px;top:0;border-top:1px solid color-mix(in srgb,var(--ink) 40%%,transparent)}
.bi{flex:1;display:flex;flex-direction:column;align-items:center;gap:4px;color:var(--muted);min-width:0}
.pill{position:relative;width:64px;height:32px;border-radius:16px;display:flex;align-items:center;justify-content:center}
.bi span{font:600 12px PJ;white-space:nowrap}
.bi.on .pill{background:var(--wash);color:var(--acci)}.bi.on span{color:var(--ink)}
.bd{position:absolute;top:2px;right:14px;text-decoration:none;min-width:16px;height:16px;border-radius:8px;background:var(--red);color:#fff;font:700 10px/16px PJ;text-align:center;padding:0 4px}
.fab{position:absolute;right:20px;bottom:96px;height:52px;border-radius:26px;background:var(--acc);color:var(--on);display:flex;align-items:center;gap:8px;padding:0 20px 0 16px;font:700 15px PJ;z-index:6}
.tray{background:var(--tray);border-radius:24px;padding:6px 0;margin:0 0 12px}
.trayh{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--acci);padding:12px 20px 8px;border-bottom:1px solid var(--hair);margin-bottom:4px}
.row{display:flex;align-items:center;gap:12px;padding:8px 14px;min-height:64px}
.tray .row+.row{border-top:1px solid var(--hair);margin-left:20px;padding-left:0}
.rt{flex:1;min-width:0}.rt b{display:block;font:600 15px PJ;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.rt b.miss{color:var(--red)}
.rt small{display:flex;gap:4px;align-items:center;font:500 12px PJ;color:var(--muted);margin-top:2px;white-space:nowrap;overflow:hidden}
.dayh{font:700 11px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--muted);padding:12px 4px 8px}
.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:12px 8px;padding:4px 0 8px}
.ft{display:flex;flex-direction:column;align-items:center;background:var(--tray);border-radius:24px;padding:14px 4px 12px;gap:2px}.ft b{font:700 13px PJ;margin-top:6px}.ft small{font:500 11px PJ;color:var(--muted)}
.me{display:flex;align-items:center;gap:12px;background:var(--wash);border-radius:24px;padding:10px 16px;margin:2px 0 4px}
.me .rt b{font-weight:700}
.chips.fit{overflow:hidden}.chip.wash{background:var(--wash2);color:var(--acci);height:40px;padding:0 12px}
.acts4{display:flex;flex-wrap:wrap;gap:4px;padding:0 8px 8px 72px}
.swp{position:relative;overflow:hidden;border-top:1px solid var(--hair)}.swp .rev{position:absolute;left:0;top:0;bottom:0;right:0;background:var(--wash2);color:var(--acci);display:flex;align-items:center;gap:8px;padding-left:20px;font:700 13px PJ}.swp .row{position:relative;background:var(--tray);transform:translateX(104px);margin-left:0}
.search{height:48px;display:flex;align-items:center;gap:10px;padding:0 16px;background:var(--tray);border-radius:24px;color:var(--muted);font:500 14px PJ;margin:0 0 10px}
.letter{padding:10px 0 6px}.letter span{display:inline-flex;width:28px;height:28px;background:var(--wash2);color:var(--acci);font:800 13px PJ;align-items:center;justify-content:center}
.rail{position:absolute;right:3px;top:150px;display:flex;flex-direction:column;gap:3px;z-index:3}.rail i{font:700 9px PJ;font-style:normal;color:var(--acci);width:14px;text-align:center}
.chead{background:var(--wash);border-radius:0 0 36px 36px;padding:6px 8px 20px}
.hb{display:flex;justify-content:space-between;align-items:center}
.hero{display:flex;flex-direction:column;align-items:center;gap:4px;padding:0 0 4px}.hero h2{font:800 26px PJ;letter-spacing:-.3px;margin-top:8px;text-align:center}.hero small{font:600 12px PJ;color:var(--muted);letter-spacing:1px}
.chead+.pad20{margin-top:16px;margin-bottom:12px}
.col.nopad>.tray,.col.nopad>.saved,.col.nopad>.del{margin-left:20px;margin-right:20px}
.num2{padding:10px 20px 4px}.num2 b{display:block;font:700 19px PJ;font-variant-numeric:tabular-nums}.num2 small{font:500 12px PJ;color:var(--muted)}
.acts3{display:flex;gap:6px;padding:6px 14px 12px;flex-wrap:wrap}.acts3 .chip{height:40px;padding:0 10px;font-size:12px;gap:5px}
.saved{display:flex;justify-content:space-between;align-items:center;padding:4px 4px 8px;gap:8px}.saved small{display:block;font:700 10px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--muted)}.saved b{font:600 13px PJ}
.del{text-align:center;color:var(--red);font:700 14px PJ;padding:14px}
.wk{display:flex;justify-content:space-around;font:700 11px PJ;letter-spacing:1px;color:var(--muted);height:28px;align-items:center}.wk i{font-style:normal;flex:1;text-align:center}
.top+.wk{margin:0 14px}
.mgrid{display:grid;grid-template-columns:repeat(7,1fr);margin:0 14px;border-top:1px solid var(--hair)}
.cell{border-right:1px solid var(--hair);border-bottom:1px solid var(--hair);padding:3px 2px;overflow:hidden;position:relative;min-width:0}
.cell:nth-child(7n){border-right:0}.cell.has{background:var(--wash)}.cell.sel{background:var(--wash2)}
.dn{display:inline-flex;width:24px;height:24px;align-items:center;justify-content:center;font:600 12px PJ}.cell.out .dn{opacity:.45}
.dn.today{background:var(--acc);color:var(--on);-webkit-mask:%(m)s center/100%% 100%%;font-weight:800}
.el{font:600 9px/13px PJ;margin-top:2px;padding-left:4px;border-left:3px solid var(--c);background:color-mix(in srgb,var(--c) 26%%,transparent);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;border-radius:3px}
.more{font:700 9px PJ;color:var(--muted);margin-top:2px;padding-left:4px}
.panel{position:absolute;left:0;right:0;bottom:80px;background:var(--tray);border-radius:28px 28px 0 0;padding:14px 20px;z-index:2}
.panel:before{content:"";display:block;width:36px;height:4px;border-radius:2px;background:var(--hair);margin:-6px auto 10px}
.phd b{font:800 17px PJ}.phd small{margin-left:8px;font:600 12px PJ;color:var(--acci)}.phd{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid var(--hair);padding-bottom:8px;margin-bottom:4px}
.ev{display:flex;align-items:center;gap:10px;min-height:48px}.ev .tm{width:42px;font:700 12px PJ;font-variant-numeric:tabular-nums;color:var(--muted)}.ev i{width:4px;align-self:stretch;margin:8px 0;border-radius:2px;background:var(--c)}
.ev b{display:block;font:600 14px PJ}.ev small{font:500 12px PJ;color:var(--muted)}
.tray .ev{padding:0 14px}
.wdays{display:flex;padding-left:34px;margin-top:4px}.wd{flex:1;text-align:center}.wd small{display:block;font:700 10px PJ;color:var(--muted);letter-spacing:1px}
.wd span{display:inline-flex;width:28px;height:28px;align-items:center;justify-content:center;font:700 13px PJ}.wd span.today{background:var(--acc);color:var(--on)}
.allday{display:flex;align-items:center;gap:8px;padding:8px 0;border-bottom:1px solid var(--hair);margin-top:4px}.allday small{width:34px;font:600 9px PJ;color:var(--muted)}.allday .chip{height:26px;font-size:11px;padding:0 10px}
.tg{position:relative;margin-top:0}
.hl{position:absolute;left:0;right:0;border-top:1px solid var(--hair)}.hl small{position:absolute;top:-7px;left:0;background:var(--paper);font:600 9px PJ;color:var(--muted);padding-right:3px}
.blk{position:absolute;background:color-mix(in srgb,var(--c) 22%%,var(--paper));border-left:3px solid var(--c);border-radius:6px;padding:2px 4px;overflow:hidden}.blk b{font:700 9px PJ}.hero{display:flex;text-align:left;align-items:stretch;gap:12px;background:var(--wash);border-radius:20px;padding:16px;margin-bottom:12px}.hero i{display:block;flex:none;width:6px;min-height:40px;border-radius:3px;background:var(--c)}.hero h2{font:800 20px PJ}.when{font:600 13px PJ;color:var(--acci);margin-top:4px}.hero small{font:500 11px PJ;color:var(--muted)}
.ph small{display:block}.chips .chip{display:inline-flex}.btnbig{background:var(--acc);color:var(--on);border-radius:999px;text-align:center;font:700 15px PJ;padding:15px;margin:0 0 12px}
.chips{display:flex;gap:8px;flex-wrap:wrap;margin-top:8px}.chip{display:inline-flex;gap:4px;align-items:center;background:var(--wash2);border-radius:999px;padding:7px 12px;font:600 12px PJ}.chip.on{background:var(--acc);color:var(--on)}
.field{background:var(--tray);border-radius:16px;padding:10px 14px;margin:10px 0}.field small{display:block;font:600 10px PJ;color:var(--muted)}.field b{font:700 15px PJ}.field.big b{font-size:22px}
.row2{display:flex;justify-content:space-between;align-items:center;padding:10px 0;border-bottom:1px solid var(--hair);font:500 13px PJ}.row2 b{font:700 13px PJ}.sw{width:38px;height:22px;border-radius:11px;background:var(--hair)}
.swatches{display:flex;gap:10px;margin-top:12px}.swatches i{width:28px;height:28px;border-radius:50%%;background:var(--c)}.savebar{position:absolute;left:0;right:0;bottom:0;padding:12px 20px;background:var(--paper)}
.blk.ghost{background:color-mix(in srgb,var(--acc) 40%%,var(--paper));border:1.5px solid var(--acc);border-left-width:1.5px}.blk.ghost small{display:block;font:600 8px PJ}.blk.wide{left:40px;right:0;padding:6px 10px;border-radius:12px}.blk.wide b{font-size:13px;display:block}.blk.wide small{font:500 11px PJ;color:var(--muted)}
.now{position:absolute;left:30px;right:0;border-top:2px solid var(--acc)}.now:before{content:"";position:absolute;left:-4px;top:-5px;width:8px;height:8px;border-radius:4px;background:var(--acc)}
.ag{display:flex;gap:10px;align-items:flex-start;margin-bottom:6px}.ag .tray{flex:1;margin:0}.dbadge{width:50px;height:58px;background:var(--tray);display:flex;flex-direction:column;align-items:center;justify-content:center;flex:none}.dbadge b{font:800 20px PJ}.dbadge small{font:700 9px PJ;color:var(--muted);letter-spacing:1px}.dbadge.today{background:var(--acc);color:var(--on)}.dbadge.today small{color:var(--on)}
"""

SCREENS = {
    "phone-keypad-empty": lambda W, H, t: phone_keypad(W, H, False),
    "phone-keypad-typed": lambda W, H, t: phone_keypad(W, H, True),
    "phone-keypad-hidden": lambda W, H, t: phone_keypad(W, H, False, True),
    "phone-keypad-clipboard": lambda W, H, t: phone_keypad(W, H, False, False, True),
    "phone-home": lambda W, H, t: phone_home(W, H),
    "phone-history": lambda W, H, t: phone_history(W, H),
    "contacts-list": lambda W, H, t: contacts_list(W, H),
    "contacts-detail": lambda W, H, t: contact_detail(W, H),
    "calendar-month": calendar_month,
    "calendar-week": calendar_week,
    "calendar-day": calendar_day,
    "calendar-agenda": calendar_agenda,
    "calendar-detail": calendar_detail,
    "calendar-form": calendar_form,
}
APP = {"phone": "phone", "contacts": "contacts", "calendar": "calendar"}

def render(name):
    app = name.split("-")[0]
    panels = ""
    for (W, H, dark) in [(360, 780, False), (360, 780, True), (320, 640, False), (320, 640, True)]:
        t = theme(app, dark)
        inner = SCREENS[name](W, H, t)
        panels += ('<div class="cell0"><div class="ph%s" style="width:%dpx;height:%dpx;%s">%s</div><div class="lab">%dp %s</div></div>' %
                   ((" dark" if dark else "") + (" w320" if W < 360 else "") + (" hasbar" if '<div class="bar">' in inner else ""), W, H, css_vars(t), inner, W, "dark" if dark else "light"))
    page = "<!doctype html><meta charset=utf-8><style>%s</style><body>%s</body>" % (CSS % {"r": RES.as_uri(), "m": MASK}, panels)
    tmp = OUT / (name + ".html"); tmp.write_text(page)
    w = 24 * 2 + 28 * 3 + 360 * 2 + 320 * 2; h = 24 * 2 + 780 + 40
    png = OUT / (name + ".raw.png")
    subprocess.run(["google-chrome", "--headless=new", "--no-sandbox", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=%s" % SCALE,
                    "--window-size=%d,%d" % (w, h), "--screenshot=%s" % png, tmp.as_uri()], check=True, capture_output=True)
    img = Image.open(png).convert("RGB")
    img.quantize(colors=96, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(OUT / (name + ".png"), optimize=True)
    png.unlink(); tmp.unlink()

if __name__ == "__main__":
    only = sys.argv[2:] 
    for n in (only or SCREENS):
        render(n); print("ok", n)
