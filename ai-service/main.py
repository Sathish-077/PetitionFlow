import io, re
from fastapi import FastAPI, File, HTTPException, UploadFile
from PIL import Image, ImageOps
from pydantic import BaseModel
from pypdf import PdfReader
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity
import pytesseract

app = FastAPI(title="PetitionFlow AI")

CATEGORIES = {
    "Land": "land patta survey boundary encroachment property revenue",
    "Road and transportation": "road pothole bus transport traffic bridge",
    "Water supply": "water drinking pipe tap supply drainage borewell",
    "Electricity": "electricity power current transformer pole voltage meter",
    "Public infrastructure": "school hospital building streetlight toilet park",
    "Welfare schemes": "pension scholarship ration welfare scheme subsidy",
}

def classify(text):
    m = TfidfVectorizer(stop_words="english").fit_transform([*CATEGORIES.values(), text])
    scores = cosine_similarity(m[-1], m[:-1])[0]
    best = scores.argmax()
    if scores[best] == 0:
        return "Other grievances", 0.0
    return list(CATEGORIES)[best], round(float(scores[best] / scores.sum()), 2)

def summarise(text):
    return " ".join(re.split(r"(?<=[.!?])\s+", " ".join(text.split()))[:3])[:500]

def find(pattern, text):
    m = re.search(pattern, text, re.I | re.M)
    return m.group(1).strip() if m else ""

def ocr(image):
    text = pytesseract.image_to_string(image, lang="eng")
    if len(text.split()) >= 5:
        return text
    # Photos with signboards: enlarge and search for scattered text
    gray = ImageOps.grayscale(image)
    if gray.width < 2000:
        gray = gray.resize((gray.width * 2, gray.height * 2))
    d = pytesseract.image_to_data(gray, lang="eng", config="--psm 11", output_type=pytesseract.Output.DICT)
    words = [w for w, c in zip(d["text"], d["conf"]) if float(c) >= 70 and len(w) > 1 and w.isalpha()]
    return " ".join(words)

@app.post("/analyze")
def analyze(file: UploadFile = File(...)):
    data = file.file.read()
    try:
        if data.startswith(b"%PDF"):
            text = "\n".join(p.extract_text() or "" for p in PdfReader(io.BytesIO(data)).pages)
        else:
            text = ocr(Image.open(io.BytesIO(data)))
    except Exception:
        raise HTTPException(422, "Could not read this file")
    category, confidence = classify(text)
    return {"text": text[:4000], "name": find(r"^\s*name\s*[:\-]\s*(.+)$", text),
            "subject": find(r"^\s*sub(?:ject)?\s*[:\-]\s*(.+)$", text),
            "category": category, "confidence": confidence, "summary": summarise(text)}

class Item(BaseModel):
    id: str
    text: str

class Duplicates(BaseModel):
    target: str
    others: list[Item]

@app.post("/duplicate-check")
def duplicate_check(r: Duplicates):
    if not r.others:
        return []
    m = TfidfVectorizer().fit_transform([r.target, *(o.text for o in r.others)])
    scores = cosine_similarity(m[0], m[1:])[0]
    found = [{"id": o.id, "score": round(float(s), 2)} for o, s in zip(r.others, scores) if s >= 0.6]
    return sorted(found, key=lambda x: -x["score"])[:5]
