#!/usr/bin/env python3
"""Zyke Contacts stage-2 mocks (docs/SUITE_DESIGN.md): favourites, search, editor and duplicates. Reuses the parts of mocks.py.
Usage: python3 mocks_contacts.py [outdir]   (run from docs/design/suite; needs Google Chrome and Pillow)."""
import sys
import mocks
from mocks import ic, avatar, status, bar, topbar, chip, tray, row, contacts_tabs

mocks.CSS += """
.ftile{display:flex;flex-direction:column;align-items:center;background:var(--tray);border-radius:24px;padding:16px 8px 14px;gap:4px;text-align:center}
.ftile b{font:700 15px PJ;margin-top:8px}.ftile small{font:500 12px PJ;color:var(--muted)}
.g2{display:grid;grid-template-columns:1fr 1fr;gap:12px;padding:4px 0 8px}
.fld{padding:8px 20px;min-height:56px}.fld small{display:block;font:500 12px PJ;color:var(--muted)}.fld b{font:500 15px PJ}.fld i{font:500 15px PJ;font-style:normal;color:var(--muted)}
.tray .fld+.fld{border-top:1px solid var(--hair);margin-left:20px;padding-left:0}
.chrow{display:flex;gap:8px;padding:2px 20px 8px;overflow:hidden}
.addrow{display:flex;align-items:center;justify-content:center;gap:6px;height:48px;font:700 14px PJ;color:var(--acci)}
.abar{position:absolute;left:0;right:0;bottom:0;background:var(--paper);border-top:1px solid var(--hair);padding:12px 20px 16px;z-index:6}
.phototray{display:flex;flex-direction:column;align-items:center;gap:10px;padding:16px 0}
.phototray .btn{flex:none;height:48px;padding:0 22px;font-size:14px}
.lab2{font:700 10px PJ;letter-spacing:1.2px;text-transform:uppercase;color:var(--muted);padding:6px 20px 0}.lab2.a{color:var(--acci)}
.after{display:flex;gap:12px;align-items:center;padding:6px 20px 12px}.after .rt small{white-space:normal}
.mc{margin-bottom:16px}.mc .pair{margin-top:12px}
.gl{display:flex;align-items:center;gap:12px;padding:10px 20px;min-height:68px}
"""

mocks.CSS += """
.dh{position:relative;background:var(--wash);border-radius:0 0 32px 32px;padding:0 0 20px;margin-bottom:16px}
.dh .hb{display:flex;justify-content:space-between;align-items:center;height:56px;padding:0 4px}.dh .hb .acts{margin:0}
.dh .hb .nm{flex:1;font:700 16px PJ;padding:0 8px;opacity:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.dh.col2 .hb .nm{opacity:1}
.dh .hero2{display:flex;flex-direction:column;align-items:center;padding:4px 20px 0}.dh .hero2 h2{font:800 24px/1.2 PJ;letter-spacing:-.2px;margin-top:16px;text-align:center}
.dh .hero2 small{font:500 14px PJ;color:var(--muted);margin-top:4px;text-align:center}
.dh.col2{padding-bottom:0}.dh.col2 .hero2{display:none}
.qa{display:flex;gap:0;padding:0 8px;margin:0 0 16px}.qa .q{flex:1;display:flex;flex-direction:column;align-items:center;gap:8px;min-width:0}
.qa .pb{width:56px;height:56px;background:var(--wash2);color:var(--acci);display:flex;align-items:center;justify-content:center}.qa .q.p .pb{background:var(--acc);color:var(--on)}
.qa .q.off .pb{background:var(--tray);color:var(--muted);opacity:.7}.qa .q span{font:600 12px PJ;color:var(--ink);white-space:nowrap}.qa .q.off span{color:var(--muted)}
.w320 .qa .pb{width:48px;height:48px}.w320 .dr .tx b.n{font-size:15px;white-space:nowrap}.w320 .dr .tail .ib{width:40px}.w320 .dr{padding-left:16px;gap:16px}.qa .q{padding:0 2px}.w320 .qa{padding:0 4px}.w320 .qa .q span{font-size:11px}
.dr{display:flex;align-items:center;min-height:64px;padding:8px 8px 8px 20px;gap:20px}
.dr .ico{width:24px;flex:none;display:flex;color:var(--acci)}.dr .ico.blank{visibility:hidden}
.dr .tx{flex:1;min-width:0}.dr .tx b{display:block;font:500 16px/1.3 PJ}.dr .tx b.n{font-variant-numeric:tabular-nums;font-weight:600}.dr .tx small{display:block;font:500 12px PJ;color:var(--muted);margin-top:2px}
.dr .tx b.wrap{white-space:normal}.dr .tail{display:flex;flex:none}.dr .tail .ib{width:44px;height:44px;color:var(--acci)}
.tray .dr+.dr{border-top:1px solid var(--hair);margin-left:64px;padding-left:0}
.tray .dr+.dr .ico{display:none}
.pill{display:inline-flex;align-items:center;height:28px;padding:0 12px;border-radius:14px;background:var(--wash2);color:var(--acci);font:700 12px PJ;white-space:nowrap}
.msg{display:flex;gap:12px;align-items:flex-start}.msg .tx b{font-weight:500;font-size:15px;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;white-space:normal}
.msg.un .tx b{font-weight:700}.dot{width:8px;height:8px;border-radius:4px;background:var(--acc);flex:none}
.acc{display:flex;gap:8px;flex-wrap:wrap;padding:4px 20px 16px}.acc .chip{height:32px;font-size:12px}
.cp{position:absolute;left:50%%;transform:translateX(-50%%);bottom:24px;background:var(--ink);color:var(--paper);font:600 13px PJ;padding:12px 18px;border-radius:20px;z-index:8;display:flex;gap:8px;align-items:center}
"""

def _hero(W, collapsed):
    big = 112 if W >= 360 else 96
    acts = '<div class="acts"><div class="ib">%s</div><div class="ib">%s</div><div class="ib">%s</div></div>' % (
        ic("ic_contacts_star_outline_24", 24), ic("ic_edit_24", 24), ic("ic_more_vert_24", 24))
    hero = '' if collapsed else '<div class="hero2">%s<h2>Aadidev Garage</h2><small>AADIDEV BIKE</small></div>' % avatar("Aadidev Garage", big, photo=True)
    return ('<div class="dh%s"><div class="hb"><div class="ib">%s</div><div class="nm">Aadidev Garage</div>%s</div>%s</div>' %
            (" col2" if collapsed else "", ic("baseline_arrow_back_24", 24), acts, hero))

def _qa(W):
    def q(icon, label, cls=""):
        return '<div class="q %s"><div class="pb peb">%s</div><span>%s</span></div>' % (cls, ic(icon, 24), label)
    return '<div class="qa">%s%s%s%s%s</div>' % (q("ic_contacts_call_24", "Call", "p"), q("ic_suite_sms_24", "Message"), q("ic_suite_chat_call_24", "WhatsApp"),
                                                q("ic_contacts_email_24", "Email", "off"), q("ic_share_24", "Share"))

def _dr(icon, title, cap, tail="", cls=""):
    ico = '<div class="ico%s">%s</div>' % (" blank" if not icon else "", ic(icon, 24) if icon else "")
    return '<div class="dr">%s<div class="tx"><b class="%s">%s</b><small>%s</small></div><div class="tail">%s</div></div>' % (ico, cls, title, cap, tail)

def detail_top(W, H):
    tailn = '<div class="ib">%s</div><div class="ib">%s</div>' % (ic("ic_suite_sms_24", 24), ic("ic_suite_chat_call_24", 24))
    phone = tray("Phone", _dr("ic_contacts_call_24", "+91 90036 13030", "Mobile · Default", tailn, "n"))
    addr = tray("Address", _dr("ic_place_24", "C1 Aeg Building, VK Rd, Peelamedu, Coimbatore, Tamil Nadu 641004", "Home", '<div class="ib">%s</div>' % ic("ic_contacts_directions_24", 24), "wrap"))
    body = _hero(W, False) + '<div class="pad20">' + _qa(W) + phone + addr + '</div>'
    return status() + '<div class="col scroll nopad">%s</div>' % body

def detail_more(W, H):
    msgs = tray("Messages", '<div class="dr msg un">%s<div class="tx"><b>Your service is ready. Please collect the bike from the garage before 6 pm today.</b><small>Today, 9:41 am</small></div><div class="dot"></div></div>' % '<div class="ico">%s</div>' % ic("ic_suite_sms_24", 24) +
                _dr(None, "Booking confirmed for Friday 11 am", "Yesterday") + _dr(None, "Thanks, see you then", "Mon 24 Nov") +
                '<div class="dr" style="min-height:56px">%s<div class="tx"><b style="color:var(--acci);font-weight:700">Open conversation</b></div></div>' % '<div class="ico blank"></div>')
    dates = tray("Dates", _dr("ic_contacts_cake_24", "14 December", "Birthday", '<span class="pill">in 12 days</span>'))
    cal = tray("Reminders and events", _dr("baseline_event_24", "Bike service with Aadidev", "Fri 5 Dec · 11:00", "") )
    acc = tray("Saved in", '<div class="acc">%s%s%s</div>' % (chip("hello@prashanthsridhar.com", True, "baseline_group_24"), chip("WhatsApp"), chip("Linked from 2 accounts")))
    body = _hero(W, True) + '<div class="pad20">' + msgs + dates + cal + acc + '</div>'
    return status() + '<div class="col scroll nopad">%s</div>' % body

def favourites(W, H):
    names = [("Amma", "+91 98430 11221"), ("Dev Patel", "+91 99620 71234"), ("Meera Nair", "+91 90036 13030"), ("Garage", "+91 96224 49004"), ("Vik", "+91 95005 54408")]
    tiles = "".join('<div class="ftile">%s<b>%s</b><small>%s</small></div>' % (avatar(n, 72 if W >= 360 else 64), n, num) for n, num in names)
    body = topbar("Favourites", "5 people", []) + '<div class="g2">%s</div>' % tiles
    return status() + '<div class="col scroll">%s</div>' % body + contacts_tabs(1)

def search(W, H):
    favs = "".join(row(avatar(n, 44), n, " " + num) for n, num in [("Meera Nair", "+91 90036 13030")])
    others = "".join(row(avatar(n, 44), n, " " + num) for n, num in [("Meera Electricals", "+91 98430 22110"), ("Kumar Meera", "+91 99620 71234")])
    body = ('<div class="search" style="margin-top:36px;color:var(--ink)">%s Meera</div>' % ic("ic_search_24", 20) +
            '<div class="dayh" style="color:var(--acci)">Favourites</div>' + tray("", favs) +
            '<div class="dayh" style="color:var(--acci)">Contacts</div>' + tray("", others))
    return status() + '<div class="col scroll">%s</div>' % body

def editor(W, H):
    def fld(label, value="", hint=""):
        return '<div class="fld"><small>%s</small>%s</div>' % (label, "<b>%s</b>" % value if value else "<i>%s</i>" % hint)
    photo = '<div class="phototray">%s<div class="btn s">%s Change photo</div></div>' % (avatar("Asha Rao", 96), ic("ic_edit_24", 20))
    kinds = '<div class="chrow">%s%s%s%s</div>' % (chip("Mobile", True), chip("Home"), chip("Work"), chip("Main"))
    body = (topbar("Edit contact", None, []) + tray("", photo) +
            tray("Name", fld("First name", "Asha") + fld("Last name", "Rao") + fld("Organisation", "", "Company")) +
            tray("Phone", fld("Phone", "+91 98765 43210") + kinds + '<div class="addrow">%s Add number</div>' % ic("ic_contacts_add_24", 20)))
    bar = '<div class="abar"><div class="pair"><div class="btn p">Save</div><div class="btn s">Cancel</div></div></div>'
    return status() + '<div class="col scroll" style="padding-bottom:100px">%s</div>%s' % (body, bar)

def duplicates(W, H):
    before = row(avatar("Meera Nair", 44), "Meera Nair", " +91 90036 13030") + row(avatar("Meera N", 44), "Meera N", " +91 90036 13030")
    after = ('<div class="lab2 a">After</div><div class="after">%s<div class="rt"><b>Meera Nair</b><small>2 cards become one, with every number and email kept</small></div></div>' %
             '<div class="peb" style="width:44px;height:44px;background:var(--wash2);display:flex;align-items:center;justify-content:center;color:var(--acci)">%s</div>' % ic("baseline_person_24", 22))
    card = '<div class="mc">%s<div class="pair"><div class="btn p">%s Join</div><div class="btn s">Keep separate</div></div></div>' % (
        tray("Same phone number", '<div class="lab2">Before</div>' + before + '<div style="border-top:1px solid var(--hair)"></div>' + after), ic("ic_person_add_24", 22))
    body = topbar("Find duplicates", "2 groups to look at", []) + card
    return status() + '<div class="col scroll">%s</div>' % body

mocks.SCREENS.update({
    "contacts-detail": lambda W, H, t: detail_top(W, H),
    "contacts-detail-scrolled": lambda W, H, t: detail_more(W, H),
    "contacts-favourites": lambda W, H, t: favourites(W, H),
    "contacts-search": lambda W, H, t: search(W, H),
    "contacts-editor": lambda W, H, t: editor(W, H),
    "contacts-duplicates": lambda W, H, t: duplicates(W, H),
})

if __name__ == "__main__":
    for n in ("contacts-detail", "contacts-detail-scrolled", "contacts-favourites", "contacts-search", "contacts-editor", "contacts-duplicates"):
        mocks.render(n); print("ok", n)
