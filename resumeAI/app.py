"""
Flask app that summarizes plain text or uploaded files using an Ollama model (llama3.2).

Usage:
    - Start a local Ollama server (default HTTP API at http://localhost:11434)
    - Install dependencies:
        pip install flask flask-cors requests PyPDF2 python-docx

Endpoints:
    GET  /health                -> {"status": "healthy", "model": "llama3.2"}
    POST /summarize             -> Accepts JSON {"text": "..."} -> returns summary
    POST /summarize-file        -> Accepts multipart/form-data file field named "file" -> returns summary

Runs on port 5000 with debug=True.
"""

import io
import json
from typing import Tuple

from flask import Flask, request, jsonify
from flask_cors import CORS
import requests
from werkzeug.utils import secure_filename

# Text extraction libraries
from PyPDF2 import PdfReader
from docx import Document

# ---------- Configuration ----------
OLLAMA_API_URL = "http://localhost:11434/api/generate"
OLLAMA_MODEL = "llama3.2"
ALLOWED_EXTENSIONS = {"pdf", "docx", "txt"}
MAX_CHARS_PER_CHUNK = 5000  # chunk size for large text
# -----------------------------------

app = Flask(__name__)
CORS(app)

# ----------------- Helper functions -----------------

def allowed_file(filename: str) -> bool:
    if not filename or "." not in filename:
        return False
    ext = filename.rsplit(".", 1)[1].lower()
    return ext in ALLOWED_EXTENSIONS

def extract_text_from_pdf(file_stream: io.BytesIO) -> str:
    reader = PdfReader(file_stream)
    texts = [page.extract_text() or "" for page in reader.pages]
    return "\n".join(texts).strip()

def extract_text_from_docx(file_stream: io.BytesIO) -> str:
    doc = Document(file_stream)
    paragraphs = [p.text for p in doc.paragraphs]
    return "\n".join(paragraphs).strip()

def extract_text_from_txt(file_stream: io.BytesIO, encoding: str = "utf-8") -> str:
    file_stream.seek(0)
    raw = file_stream.read()
    if isinstance(raw, bytes):
        try:
            text = raw.decode(encoding)
        except Exception:
            text = raw.decode("latin-1", errors="ignore")
    else:
        text = str(raw)
    return text.strip()

def extract_text_from_uploaded_file(file_storage) -> Tuple[str, str]:
    filename = secure_filename(file_storage.filename)
    ext = filename.rsplit(".", 1)[1].lower() if "." in filename else ""
    file_bytes = file_storage.read()
    file_stream = io.BytesIO(file_bytes)

    if ext == "pdf":
        text = extract_text_from_pdf(file_stream)
    elif ext == "docx":
        text = extract_text_from_docx(file_stream)
    elif ext == "txt":
        text = extract_text_from_txt(file_stream)
    else:
        raise ValueError(f"Unsupported file type: .{ext}")

    return text, ext

def call_ollama_summary(prompt_text: str, model: str = OLLAMA_MODEL, max_tokens: int = 256, temperature: float = 0.2, timeout: int = 120) -> str:
    """
    Calls Ollama streaming API and returns a concatenated summary string.
    """
    prompt = (
        "You are a helpful assistant. Provide a short, clear and concise summary "
        "of the following content. Keep it short and effective and include the most important points.\n\n"
        f"CONTENT:\n{prompt_text}\n\nSUMMARY:"
    )

    payload = {
        "model": model,
        "prompt": prompt,
        "max_tokens": max_tokens,
        "temperature": temperature
    }

    try:
        resp = requests.post(OLLAMA_API_URL, json=payload, stream=True, timeout=timeout)
    except requests.RequestException as e:
        raise RuntimeError(f"Failed to reach Ollama API at {OLLAMA_API_URL}: {e}")

    if resp.status_code != 200:
        raise RuntimeError(f"Ollama API error (status {resp.status_code}): {resp.text}")

    summary_text = ""
    try:
        for line in resp.iter_lines(decode_unicode=True):
            if line:
                try:
                    data = json.loads(line)
                    summary_text += data.get("response", "")
                except json.JSONDecodeError:
                    continue
    except Exception as e:
        raise RuntimeError(f"Error reading Ollama streaming response: {e}")

    return summary_text.strip()

# ----------------- Flask routes -----------------

@app.route("/health", methods=["GET"])
def health():
    return jsonify({"status": "healthy", "model": OLLAMA_MODEL})

@app.route("/summarize", methods=["POST"])
def summarize_text():
    if not request.is_json:
        return jsonify({"success": False, "error": "Request content-type must be application/json."}), 400

    data = request.get_json(silent=True)
    if not data or not isinstance(data.get("text"), str) or data.get("text").strip() == "":
        return jsonify({"success": False, "error": "Missing or empty 'text' field."}), 400

    text = data["text"].strip()

    # Handle large text by chunking
    chunks = [text[i:i+MAX_CHARS_PER_CHUNK] for i in range(0, len(text), MAX_CHARS_PER_CHUNK)]
    summaries = []

    for idx, chunk in enumerate(chunks, start=1):
        try:
            summaries.append(call_ollama_summary(chunk))
        except Exception as e:
            return jsonify({"success": False, "error": f"Chunk {idx} failed: {str(e)}"}), 500

    combined_summary = " ".join(summaries)
    return jsonify({
        "success": True,
        "summary": combined_summary,
        "model": OLLAMA_MODEL,
        "original_length": len(text)
    })

@app.route("/summarize-file", methods=["POST"])
def summarize_file():
    if "file" not in request.files:
        return jsonify({"success": False, "error": "No file part in request."}), 400

    file = request.files["file"]
    if file.filename == "" or not allowed_file(file.filename):
        return jsonify({"success": False, "error": f"Invalid or missing file. Allowed: {', '.join(sorted(ALLOWED_EXTENSIONS))}."}), 400

    try:
        text, ext = extract_text_from_uploaded_file(file)
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 400

    if not text.strip():
        return jsonify({"success": False, "error": "Uploaded file contains no extractable text."}), 400

    # Split large text into chunks
    chunks = [text[i:i+MAX_CHARS_PER_CHUNK] for i in range(0, len(text), MAX_CHARS_PER_CHUNK)]
    summaries = []

    for idx, chunk in enumerate(chunks, start=1):
        try:
            summaries.append(call_ollama_summary(chunk))
        except Exception as e:
            return jsonify({"success": False, "error": f"Chunk {idx} failed: {str(e)}"}), 500

    combined_summary = " ".join(summaries)
    return jsonify({
        "success": True,
        "summary": combined_summary,
        "model": OLLAMA_MODEL,
        "file_extension": ext,
        "original_length": len(text)
    })

# ----------------- Run server -----------------
if __name__ == "__main__":
    port = 5000
    print(f"Starting Flask server on http://0.0.0.0:{port} (debug=True). Ollama API: {OLLAMA_API_URL}, model: {OLLAMA_MODEL}")
    app.run(host="0.0.0.0", port=port, debug=True)
