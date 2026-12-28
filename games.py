"""Smart Rehab games. Controlled only by the angle the phone sends over Wi-Fi (UDP 5005)."""
import math, random, socket, time, tkinter as tk

PORT, W, H = 5005, 900, 600
NAMES = ["Target reaching", "Balloon pop", "Moving target", "Range challenge"]
LEVELS = {"Easy": (12, 0.6), "Medium": (8, 1.0), "Hard": (5, 1.5)}  # tolerance in degrees, speed

class Game:
    def __init__(self, name, top=90, level="Easy"):
        self.name, self.top = name, top
        self.tol, self.speed = LEVELS[level]
        self.score, self.t, self.held, self.on = 0, 0.0, 0.0, 0.0
        self.target, self.x, self.armed = top * 0.7, 1.0, True

    def update(self, angle, dt):
        self.t += dt
        near = abs(angle - self.target) <= self.tol
        if self.name == NAMES[0]:
            self.held = self.held + dt if near else 0
            if self.held >= 0.5:
                self.score, self.held = self.score + 1, 0
                low = self.target > self.top * 0.5
                self.target = self.top * random.uniform(*((0.15, 0.4) if low else (0.6, 1.0)))
        elif self.name == NAMES[1]:
            self.x -= dt * 0.2 * self.speed  # balloon drifts left towards the player at x = 0.2
            hit = near and abs(self.x - 0.2) < 0.05
            self.score += hit
            if hit or self.x < 0:
                self.x, self.target = 1.0, self.top * random.uniform(0.2, 1.0)
        elif self.name == NAMES[2]:
            self.target = self.top * (0.6 - 0.3 * math.cos(self.t * self.speed))
            self.on += dt if near else 0
            self.score = round(100 * self.on / self.t) if self.t else 0
        else:
            self.target = self.top
            self.held = self.held + dt if self.armed and angle >= self.top - self.tol else 0
            if self.held >= 1:
                self.score, self.armed, self.held = self.score + 1, False, 0
            if angle < 15:
                self.armed = True

def my_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1))
        return s.getsockname()[0]
    except OSError:
        return "unknown (run ipconfig)"
    finally:
        s.close()

def main():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("", PORT))
    sock.setblocking(False)
    root = tk.Tk()
    root.title("Smart Rehab games")
    bar = tk.Frame(root)
    bar.pack()
    level = tk.StringVar(value="Easy")
    top = tk.IntVar(value=90)
    state = {"game": None, "angle": 0.0, "seen": 0.0, "last": time.monotonic()}

    def play(name):
        state["game"] = Game(name, top.get(), level.get())

    for n in NAMES:
        tk.Button(bar, text=n, font=("Segoe UI", 12), command=lambda n=n: play(n)).pack(side="left", padx=4)
    tk.OptionMenu(bar, level, *LEVELS).pack(side="left")
    tk.Label(bar, text="Max angle").pack(side="left")
    tk.Spinbox(bar, from_=30, to=140, textvariable=top, width=5).pack(side="left")
    c = tk.Canvas(root, width=W, height=H, bg="#0b2a4a", highlightthickness=0)
    c.pack()

    def y(a):
        return H - 40 - (H - 100) * max(0, min(a / state["game"].top, 1.15)) / 1.15

    def dot(px, py, r, colour):
        c.create_oval(px - r, py - r, px + r, py + r, fill=colour, outline="")

    def text(msg, py=30):
        c.create_text(W / 2, py, text=msg, fill="white", font=("Segoe UI", 18))

    def tick():
        now = time.monotonic()
        dt, state["last"] = now - state["last"], now
        try:
            while True:
                value = float(sock.recv(64))
                if 0 <= value <= 180:
                    state["angle"], state["seen"] = value, now
        except (BlockingIOError, ValueError, ConnectionError):
            pass
        g, live = state["game"], now - state["seen"] < 0.5
        c.delete("all")
        if not live:
            text(f"No signal. Calibrate on the phone and enter this PC address: {my_ip()}", H / 2)
        elif not g:
            text("Choose a game. Stop if you feel pain or dizziness.", H / 2)
        else:
            g.update(state["angle"], min(dt, 0.1))
            px = W * 0.2
            tx = W * g.x if g.name == NAMES[1] else px
            if g.name == NAMES[1]:
                dot(tx, y(g.target), 32, "#ff6f61")
            else:
                c.create_rectangle(px - 60, y(g.target + g.tol), px + 60, y(g.target - g.tol), outline="#5fe0c8", width=4)
            dot(px, y(state["angle"]), 18, "#ffd166")
            unit = "% on target" if g.name == NAMES[2] else " points"
            text(f"{g.name}: {g.score}{unit}    Angle {state['angle']:.0f}°")
        root.after(20, tick)

    tick()
    root.mainloop()

if __name__ == "__main__":
    main()
