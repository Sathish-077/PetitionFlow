from main import Duplicates, Item, classify, duplicate_check, summarise

def test_water_category():
    assert classify("no drinking water supply")[0] == "Water supply"

def test_unknown_category():
    assert classify("zzz qqq") == ("Other grievances", 0.0)

def test_summary_is_short():
    assert summarise("One. Two. Three. Four.") == "One. Two. Three."

def test_duplicate_found():
    r = Duplicates(target="road has potholes", others=[Item(id="a", text="road has potholes"), Item(id="b", text="pension delayed")])
    assert [x["id"] for x in duplicate_check(r)] == ["a"]
