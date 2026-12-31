"""Installs version 0.2.0 of the app and fills it with a small diary through its own screens, for upgrade tests.

In a script of your own, run from the project's root through tools/emulator.sh run:

    import sys
    sys.path.insert(0, "tools")
    from ui import *
    from seed_0_2_0 import seed
    from dump_diary import dump

    seed()                                                  # version 0.2.0 with the diary below
    before = dump()                                         # what it has stored
    install("app/build/outputs/apk/debug/app-debug.apk")    # the update
    start()
    ...                                                     # look at the new version, compare with dump()

What seed() leaves in the app, all dated today, with the app in Swedish:
  goal        suggested: man, born 1990, 180 cm, 82,5 kg, "Går eller står en del", -0,5 kg per week,
              exercise added to the budget. The suggestion it saves depends on the year, because the man gets
              older: 1 890 kcal per day in 2026, 1 880 in 2027.
  breakfast   Havregrynsgrot, 1,5 portions of 250 kcal = 375 kcal, also kept as a saved food
  lunch       Kottbullar, 180 g at 220 kcal per 100 g = 396 kcal
  exercise    Promenad, 45 minutes, 300 kcal
seed() returns the figures the day then shows, for example {"goal": 1890, "eaten": 771, "burned": 300, "left": 1419},
and shown(1890) writes a number the way the Swedish screens do.

The old build is not in the repository. It is looked for in ~/.cache/kalorisparare/app-0.2.0-debug.apk. To make it
again: check out the tag v0.2.0 somewhere else, run assembleDebug there on this computer (an update only installs
over a build signed with the same debug key), and copy app/build/outputs/apk/debug/app-debug.apk to that place.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ui import *  # noqa: E402

OLD_APK = os.path.expanduser("~/.cache/kalorisparare/app-0.2.0-debug.apk")


def shown(number):
    """A number as the Swedish screens write it: 1 890, with a hard space."""
    return f"{number:,}".replace(",", "\xa0")


def expected():
    """What the day shows after seed(). The suggested goal follows the phone's calendar year."""
    age = int(sh("date", "+%Y").strip()) - 1990
    resting = 10 * 82.5 + 6.25 * 180 - 5 * age + 5
    goal = math.floor((resting * 1.375 - 0.5 * 7700 / 7) / 10 + 0.5) * 10
    return {"goal": goal, "eaten": 771, "burned": 300, "left": goal + 300 - 771}


def seed():
    if not os.path.exists(OLD_APK):
        sys.exit(f"seed_0_2_0.py: {OLD_APK} is missing. The top of this file says how to make it again.")
    install(OLD_APK)
    start(locale="sv-SE", clear=True)

    wait_for("Sätt mål")
    tap("Sätt mål")
    wait_for("Dagligt mål")
    tap("Man")
    fill("Födelseår", "1990")
    fill("Längd (cm)", "180")
    fill("Vikt (kg)", "82,5")
    swipe()
    swipe()
    tap("Går eller står en del")
    tap("\u22120,5 kg")
    tap("Spara mål")

    wait_for("Lägg till mat i Frukost")
    tap("Lägg till mat i Frukost")
    fill("Mat", "Havregrynsgrot")
    fill("kcal per portion", "250")
    fill("Portioner", "1,5", erase=3)
    tap("Spara till nästa gång")
    tap("Spara")

    wait_for("Lägg till mat i Lunch")
    tap("Lägg till mat i Lunch")
    fill("Mat", "Kottbullar")
    tap("Gram")
    fill("kcal per 100 g", "220")
    fill("Gram", "180", erase=4, index=-1)
    tap("Spara")

    wait_for("Lägg till mat i Lunch")
    swipe()
    tap("Lägg till träning")
    fill("Aktivitet", "Promenad")
    fill("Förbrända kcal", "300")
    fill("Minuter (valfritt)", "45")
    tap("Spara")
    wait_for("Promenad")
    swipe(up=False)
    on_screen, day = texts(), expected()
    for wanted in (*(shown(number) for number in day.values()), "Havregrynsgrot", "Kottbullar"):
        if wanted not in on_screen:
            sys.exit(f"seed_0_2_0.py: version 0.2.0 does not show {wanted!r} after seeding: {on_screen}")
    sh("sync")
    return day


if __name__ == "__main__":
    print("Version 0.2.0 now shows:", seed())
