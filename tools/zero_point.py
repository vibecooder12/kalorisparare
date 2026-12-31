#!/usr/bin/env python3
"""Which foods of the bundled list cost no points in points mode.

The rules follow WeightWatchers' list of ZeroPoint foods as published in September 2025: fruit, vegetables,
potatoes, beans, peas and lentils, eggs, fish and shellfish, skinless poultry, lean meat, tofu, plain oats, corn,
and plain fat-free yoghurt and quark. A food counts only as it is: not fried, breaded, dried, sweetened, in oil or
as part of a dish. Run this file to list what the rules pick from the bundled list.
"""
import pathlib
import re

FRUIT = """äpple päron banan apelsin clementin mandarin satsuma grapefrukt citron lime vindruvor vindruva druvor melon
vattenmelon honungsmelon nätmelon cantaloupemelon galiamelon ananas mango papaya kiwi kiwifrukt persika nektarin plommon
aprikos körsbär bigarråer jordgubbar jordgubbe hallon blåbär björnbär lingon tranbär hjortron vinbär krusbär granatäpple
fikon sharon sharonfrukt persimon passionsfrukt guava carambola pomelo kumquat smultron havtorn litchi physalis
bär frukt fruktsallad""".split()
VEGETABLES = """tomat tomater körsbärstomat gurka morot morötter blomkål broccoli vitkål rödkål grönkål brysselkål
savojkål salladskål spetskål kinakål kål pak isbergssallad romansallad rucola machesallad bladspenat spenat mangold
lök rödlök purjolök vitlök salladslök schalottenlök gräslök paprika chilipeppar chili aubergine zucchini squash pumpa
selleri rotselleri blekselleri stjälkselleri rödbeta rödbetor kålrot rova majrova palsternacka jordärtskocka
kronärtskocka sparris champinjon champinjoner svamp kantarell kantareller karljohansvamp shiitake ostronskivling
haricots vaxbönor brytbönor skärbönor sockerärtor sockerärter fänkål rädisa rädisor rättika kålrabbi bambuskott
böngroddar groddar alfalfagroddar nässlor surkål wokgrönsaker grönsaksblandning grönsaker rabarber okra
endive cikoria""".split()
STARCHY = "potatis färskpotatis sötpotatis kassava jams taro kokbanan kastanj kastanjer majs majskolv".split()
LEGUMES = """bönor kikärtor kikärter linser ärtor ärter sojabönor edamame mungbönor kidneybönor bondbönor limabönor
böna vignabönor åkerbönor""".split()
EGGS = "ägg äggvita äggula".split()
FISH = """lax regnbågslax torsk sej kolja sill strömming makrill tonfisk rödspätta hälleflundra sik abborre gädda gös
röding öring forell ål piggvar sjötunga kummel pangasius tilapia räka räkor krabba hummer kräfta kräftor musslor
mussla blåmussla blåmusslor ostron bläckfisk kammussla kammusslor havskräfta havskräftor sardin sardiner skarpsill
slätvar marulk havskatt lubb långa vitling braxen siklöja harr lake stenbit""".split()
POULTRY = "kyckling kalkon höna".split()
MEAT = "nöt kalv gris lamm älg ren hjort rådjur vildsvin hare kanin häst får get".split()
SOY = "tofu tempeh".split()
DAIRY = "yoghurt kvarg keso grynost matyoghurt soygurt".split()
OATS = "havregryn".split()
COLOURS = "gröna röda svarta vita gula bruna".split()

# Anything prepared with fat or sugar, dried, or made into a dish or a drink.
NEVER = """stekt stekta friterad friterade fritös panerad panerade olja socker sockrad sötad torkad torkade juice
saft nektar sylt mos marmelad kompott kräm soppa gryta gratäng sås puré chips pommes inlagd inlagda sockerlag grädde
smör majonnäs bröd mjöl stärkelse flingor dryck pulver kanderad glaserad smaksatt pastej korv bacon marinerad
marinerade konc koncentrat gelé kaka paj pudding pizza pasta ris nudlar soja dressing creme crème ost bearnaise
margarin kokosmjölk röra sallad snacks""".split()
# The same, as parts of longer words: "tomatsås", "rapsolja", "lättsockrad", "råstekt".
NEVER_WITHIN = """sås olja sockra sylta torka stuva gratin dressing majonnäs chutney stroganoff bordelaise marinad
hasselback rostad ströbröd matjes wokad stekt rullpack""".split() + ["m fett"]
# Cured and deli meats are not on the list of lean meats.
NOT_MEAT = "rimmad rimmat saltad saltat pålägg skinka späck ister talg fläsk sida revben blod kassler".split()


def is_zero(name, fat):
    """True if the food costs no points. `fat` is its grams of fat per 100 g, or None."""
    words = re.findall(r"[a-zåäöéèü]+", name.lower())
    if not words:
        return False
    first, rest = words[0], words[1:]
    if first in COLOURS and rest:
        first, rest = rest[0], rest[1:]
    if first not in LEGUMES and any(word in NEVER for word in rest):
        return False
    if first == "havregrynsgröt":
        return "mjölk" not in rest
    animal = first in FISH or first in POULTRY or first in MEAT
    # Roasted in the oven is how lean meat and fish are cooked without fat.
    after = " ".join(rest).replace("ugnsstekt", "") if animal else " ".join(rest)
    # Dried beans and lentils are the same food as cooked ones.
    if first in LEGUMES:
        after = after.replace("torka", "")
        rest = [word for word in rest if not word.startswith("torka")]
        if any(word in NEVER for word in rest):
            return False
    if any(part in after for part in NEVER_WITHIN):
        return False
    # Canned fruit is in syrup unless it says otherwise, and red cabbage is cooked with sugar.
    if first in FRUIT and "konserv" in rest and "osötad" not in rest:
        return False
    if first == "rödkål" and rest:
        return False
    if first in FRUIT or first in VEGETABLES or first in STARCHY or first in LEGUMES or first in EGGS or first in FISH:
        return True
    if first in SOY or first in OATS:
        return True
    if first in POULTRY:
        return fat is not None and fat <= 10 and "m. skinn" not in name
    if first in MEAT:
        return fat is not None and fat <= 10 and "rökt" not in after and not any(word in NOT_MEAT for word in rest)
    if first in DAIRY:
        return "naturell" in rest and fat is not None and fat <= (1.0 if first == "kvarg" else 0.5)
    return False


if __name__ == "__main__":
    tsv = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/livsmedel.tsv"
    for line in tsv.read_text(encoding="utf-8").splitlines():
        columns = line.split("\t")
        fat = float(columns[5]) if columns[5] else None
        if is_zero(columns[1], fat):
            print(columns[1])
