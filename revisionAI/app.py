from flask import Flask, request, jsonify
import ollama
import pdfplumber
import docx
import os
import re

app = Flask(__name__)

def extract_text(file_path, file_type):
    """Extract text from PDF, DOCX, or TXT."""
    if file_type == "pdf":
        print(f"[INFO] Extracting text from PDF: {file_path}")
        text = ""
        with pdfplumber.open(file_path) as pdf:
            for i, page in enumerate(pdf.pages):
                page_text = page.extract_text() or ""
                print(f"[INFO] Extracted page {i+1} text length: {len(page_text)}")
                text += page_text + "\n"
        return text
    elif file_type in ["docx", "doc"]:
        print(f"[INFO] Extracting text from Word document: {file_path}")
        doc = docx.Document(file_path)
        text = "\n".join([p.text for p in doc.paragraphs])
        print(f"[INFO] Extracted text length: {len(text)}")
        return text
    elif file_type == "txt":
        print(f"[INFO] Reading text file: {file_path}")
        with open(file_path, "r", encoding="utf-8") as f:
            text = f.read()
        print(f"[INFO] Extracted text length: {len(text)}")
        return text
    else:
        print(f"[WARN] Unsupported file type: {file_type}")
        return ""

def split_by_chapters(text):
    """Split text into chapters/sections using common headings like 'Module' or 'Chapter'."""
    pattern = re.compile(r'(Module|Chapter|Section)\s+\d+[:\.\s]', re.IGNORECASE)
    splits = list(pattern.finditer(text))
    chunks = []

    if not splits:
        return [text]  # no chapters detected, return full text

    for i in range(len(splits)):
        start = splits[i].start()
        end = splits[i+1].start() if i+1 < len(splits) else len(text)
        chunk_text = text[start:end].strip()
        if chunk_text:
            chunks.append(chunk_text)
    return chunks

@app.route("/generate-questions", methods=["POST"])
def generate_questions():
    print("[INFO] Received request for /generate-questions")

    if "file" not in request.files:
        print("[ERROR] No file provided")
        return jsonify({"error": "No file provided"}), 400

    file = request.files["file"]
    filename = file.filename
    file_ext = filename.split(".")[-1].lower()
    temp_path = os.path.join("temp_upload", filename)
    os.makedirs("temp_upload", exist_ok=True)
    file.save(temp_path)
    print(f"[INFO] File saved temporarily at: {temp_path}")

    # Extract text
    course_text = extract_text(temp_path, file_ext)
    os.remove(temp_path)
    print(f"[INFO] Temporary file deleted: {temp_path}")

    if not course_text.strip():
        print("[ERROR] Extracted text is empty")
        return jsonify({"error": "Could not extract text from file"}), 400

    # Split into chapters/sections
    chapters = split_by_chapters(course_text)
    print(f"[INFO] Detected {len(chapters)} chapters/sections")

    results = []
    for idx, chapter in enumerate(chapters):
        print(f"[INFO] Generating questions for chapter {idx+1}/{len(chapters)} (length {len(chapter.split())} words)")
        response = ollama.chat(
            model="mistral",
            messages=[
                {"role": "system", "content": "You are an educational assistant that generates exam questions."},
                {"role": "user", "content": f"Generate 3-5 multiple choice questions with answers based on this text:\n\n{chapter}"}
            ]
        )
        results.append({
            "chapter": f"Chapter {idx+1}",
            "questions": response["message"]["content"]
        })

    print("[INFO] All chapters processed, returning structured questions")
    return jsonify({"chapters": results})

if __name__ == "__main__":
    print("[INFO] Starting Flask server on http://127.0.0.1:5002")
    app.run(debug=True, port=5002)

