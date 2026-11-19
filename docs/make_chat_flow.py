"""Draws the flowchart of the customer chat as an SVG (the colours are the ones of the application)."""
import sys

INK, BLUE, LIGHT, PALE, RED, PALE_RED = "#0f1b33", "#0047bb", "#3db5e6", "#eaf2fd", "#c62828", "#fdecea"
W, H = 1500, 1560
C, S, A = 255, 750, 1245            # centres of the three lanes
parts = []


def add(s):
    parts.append(s)


def text(cx, cy, lines, size=15, fill=INK, weight="500", anchor="middle"):
    top = cy - (len(lines) - 1) * 10
    for i, line in enumerate(lines):
        add(f'<text x="{cx}" y="{top + i * 20 + 5}" text-anchor="{anchor}" font-size="{size}" '
            f'font-weight="{weight}" fill="{fill}">{line}</text>')


def box(cx, cy, w, lines, stroke=BLUE, fill="#ffffff", textfill=INK):
    h = 20 * len(lines) + 26
    add(f'<rect x="{cx - w / 2}" y="{cy - h / 2}" width="{w}" height="{h}" rx="12" fill="{fill}" stroke="{stroke}" stroke-width="2"/>')
    text(cx, cy, lines, fill=textfill)
    return cy - h / 2, cy + h / 2     # top, bottom


def diamond(cx, cy, w, h, lines):
    add(f'<polygon points="{cx},{cy - h / 2} {cx + w / 2},{cy} {cx},{cy + h / 2} {cx - w / 2},{cy}" fill="{PALE}" stroke="{BLUE}" stroke-width="2"/>')
    text(cx, cy, lines, weight="700")


def arrow(points, label=None, lx=0, ly=0, both=False):
    d = " ".join(f"{x},{y}" for x, y in points)
    start = ' marker-start="url(#head)"' if both else ""
    add(f'<polyline points="{d}" fill="none" stroke="{INK}" stroke-width="2" marker-end="url(#head)"{start}/>')
    if label:
        add(f'<text x="{lx}" y="{ly}" font-size="13" font-weight="700" fill="{BLUE}" text-anchor="middle">{label}</text>')


add(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" font-family="Plus Jakarta Sans, Segoe UI, Arial, sans-serif">')
add(f'<defs><marker id="head" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse">'
    f'<path d="M0,0 L10,5 L0,10 z" fill="{INK}"/></marker></defs>')
add(f'<rect width="{W}" height="{H}" fill="#ffffff"/>')

# title
text(W / 2, 38, ["Customer chat: from the first message to the end of the chat"], size=24, weight="800")

# lanes
for x, w, name in ((30, 450, "Customer"), (495, 510, "System"), (1020, 450, "Support agent")):
    add(f'<rect x="{x}" y="70" width="{w}" height="1380" rx="14" fill="#f7f9fd" stroke="#dbe3f1"/>')
    add(f'<rect x="{x}" y="70" width="{w}" height="40" rx="14" fill="{BLUE}"/>')
    text(x + w / 2, 90, [name], fill="#ffffff", size=17, weight="800")

# row 1-2: the customer starts
t1, b1 = box(C, 160, 300, ["Opens the public page", "/chat/start"])
t2, b2 = box(C, 260, 300, ["Enters name, CPR, mobile", "and the topic of the problem"])
arrow([(C, b1), (C, t2)])
ts1, bs1 = box(S, 260, 380, ["System creates the chat: WAITING", "and looks up the CPR:", "customer record found or not"])
arrow([(C + 150, 260), (S - 190, 260)])
ta1, ba1 = box(A, 260, 330, ["The agent queue shows the chat", "(refreshes every 3 seconds;", "turns red after 10 minutes)"])
arrow([(S + 190, 260), (A - 165, 260)])

# customer waits
t3, b3 = box(C, 420, 300, ["Waits, and can already", "write a message"])
arrow([(C, b2), (C, t3)])

# the agent decides
diamond(A, 420, 250, 110, ["An agent decides"])
arrow([(A, ba1), (A, 365)])

# reject branch (system lane)
te, be = box(S, 580, 340, ["The agent rejects the chat", "→ ENDED. The customer reads a", "message (record found or not)"], stroke=RED, fill=PALE_RED)
arrow([(A - 125, 420), (S, 420), (S, te)], "Reject", (A - 190, 410))

# accept branch
ta2, ba2 = box(A, 580, 330, ["Accept: one conditional update", "WAITING → ACTIVE", "(only one agent can win)"])
arrow([(A, 475), (A, ta2)], "Accept", A + 38, 506)

# customer cancel or timeout (lane bottom left)
tc4, bc4 = box(C, 1040, 320, ["The customer cancels, or 60 minutes", "pass and the customer's page is", "closed → ENDED (system closes it)"], stroke=RED, fill=PALE_RED)
arrow([(C - 150, 420), (60, 420), (60, 1040), (C - 160, 1040)])
add(f'<text x="48" y="730" font-size="13" font-weight="700" fill="{BLUE}" text-anchor="middle" transform="rotate(-90 48 730)">cancel / timeout</text>')

# active chat
tc5, bc5 = box(C, 700, 300, ["Chats with the agent;", "sends a photo only", "when the agent asks"])
arrow([(C, b3), (C, tc5)], "agent accepts", C + 70, 565)
ts2, bs2 = box(S, 700, 340, ["ACTIVE: messages travel over a", "WebSocket in both directions;", "the whole chat is sent at each", "connection, so none is lost"])
ta3, ba3 = box(A, 700, 330, ["Chats with the customer;", "up to 5 photos (JPG or PNG,", "2 MB each), stored encrypted"])
arrow([(A, ba2), (A, ta3)])
arrow([(A - 165, 700), (S + 170, 700)], both=True)
arrow([(S - 170, 700), (C + 150, 700)], both=True)

# verify
ta4, ba4 = box(A, 850, 330, ["Verify tab: date of birth and", "mobile must match, plus one of", "address, email, last transaction"])
arrow([(A, ba3), (A, ta4)])
diamond(A, 990, 250, 110, ["Verified?"])
arrow([(A, ba4), (A, 935)])

# failed
tf, bf = box(S, 990, 340, ["End chat · failed check", "audit: Verification failed", "→ ENDED"], stroke=RED, fill=PALE_RED)
arrow([(A - 125, 990), (S + 170, 990)], "No", A - 150, 980)

# passed
ta5, ba5 = box(A, 1140, 330, ["The customer file opens", "(card numbers masked)", "audit: Verification passed"])
arrow([(A, 1045), (A, ta5)], "Yes", A + 22, 1085)
ta6, ba6 = box(A, 1270, 330, ["The agent freezes a lost card or", "sends a request to the Cards or", "Fraud team (their own flow)"])
arrow([(A, ba5), (A, ta6)])
ta7, ba7 = box(A, 1380, 330, ["The agent ends the chat"])
arrow([(A, ba6), (A, ta7)])

# ended
tend, bend = box(S, 1380, 340, ["Chat status: ENDED"], stroke=INK, fill=INK, textfill="#ffffff")
arrow([(A - 165, 1380), (S + 170, 1380)])
arrow([(S, bf), (S, tend)])
tc6, bc6 = box(C, 1380, 320, ["The customer's page loads once more:", "optional rating, a thumb for solved", "yes or no, and permission to call"])
arrow([(S - 170, 1380), (C + 160, 1380)])

# footer
text(W / 2, 1490, ["Every step above is written to the append-only audit log (who, what, when). No full card number and no password is ever logged."],
     size=14, fill=INK, weight="600")
add("</svg>")
open(sys.argv[1], "w", encoding="utf8").write("\n".join(parts))
print("written", sys.argv[1])
