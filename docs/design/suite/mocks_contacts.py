#!/usr/bin/env python3
"""Zyke Contacts stage-2 mocks (docs/SUITE_DESIGN.md): favourites, search, editor and duplicates. Reuses the parts of mocks.py.
Usage: python3 mocks_contacts.py [outdir]   (run from docs/design/suite; needs Google Chrome and Pillow)."""
import sys
import mocks
from mocks import ic, avatar, status, dock, topbar, chip, tray, row, contacts_tabs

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
    "contacts-favourites": lambda W, H, t: favourites(W, H),
    "contacts-search": lambda W, H, t: search(W, H),
    "contacts-editor": lambda W, H, t: editor(W, H),
    "contacts-duplicates": lambda W, H, t: duplicates(W, H),
})

if __name__ == "__main__":
    for n in ("contacts-favourites", "contacts-search", "contacts-editor", "contacts-duplicates"):
        mocks.render(n); print("ok", n)
