from flask import Flask, request, jsonify
from flask_cors import CORS
from transformers import pipeline
import logging

# ==============================
# Configuration
# ==============================
app = Flask(__name__)
CORS(app)  # pour communication avec Spring Boot ou frontend JS

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

# ==============================
# Chargement des modèles
# ==============================
logger.info("Chargement des modèles...")

# Correcteur grammatical anglais
grammar_corrector = pipeline(
    "text2text-generation",
    model="vennify/t5-base-grammar-correction",
    tokenizer="vennify/t5-base-grammar-correction"
)

# Traduction
translator_en_fr = pipeline("translation_en_to_fr", model="Helsinki-NLP/opus-mt-en-fr")
translator_fr_en = pipeline("translation_fr_to_en", model="Helsinki-NLP/opus-mt-fr-en")

# Paraphrase
# paraphraser = pipeline("text2text-generation", model="Vamsi/T5_Paraphrase_Paws")
# paraphraser = pipeline("text2text-generation", model="eugenesiow/bart-paraphrase")
paraphraser = pipeline("text2text-generation", model="ramsrigouthamg/t5_paraphraser")


logger.info("Tous les modèles sont chargés !")

# ==============================
# Endpoints
# ==============================

@app.route("/health", methods=["GET"])
def health():
    return jsonify({"status": "healthy"}), 200

@app.route("/grammar", methods=["POST"])
def grammar():
    data = request.get_json()
    text = data.get("text", "")
    if not text.strip():
        return jsonify({"error": "Le texte est vide"}), 400

    corrected = grammar_corrector(text, max_length=64)[0]["generated_text"]
    return jsonify({"original": text, "corrected": corrected}), 200

@app.route("/translate/en-fr", methods=["POST"])
def translate_en_fr():
    data = request.get_json()
    text = data.get("text", "")
    if not text.strip():
        return jsonify({"error": "Le texte est vide"}), 400

    translated = translator_en_fr(text)[0]["translation_text"]
    return jsonify({"original": text, "translated": translated}), 200

@app.route("/translate/fr-en", methods=["POST"])
def translate_fr_en():
    data = request.get_json()
    text = data.get("text", "")
    if not text.strip():
        return jsonify({"error": "Le texte est vide"}), 400

    translated = translator_fr_en(text)[0]["translation_text"]
    return jsonify({"original": text, "translated": translated}), 200

@app.route("/paraphrase", methods=["POST"])
def paraphrase():
    data = request.get_json()
    text = data.get("text", "")
    if not text.strip():
        return jsonify({"error": "Le texte est vide"}), 400

    # Pas besoin de "paraphrase:" ici
    paraphrases = paraphraser(
        text,
        max_length=64,
        num_return_sequences=3,   # génère 3 variantes
        num_beams=10,             # améliore la qualité
    )

    results = [p["generated_text"] for p in paraphrases]

    return jsonify({
        "original": text,
        "reformulations": results
    }), 200


# ==============================
# Lancement du microservice
# ==============================
if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5004, debug=True)
