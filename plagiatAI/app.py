from flask import Flask, request, jsonify
from flask_cors import CORS
from sentence_transformers import SentenceTransformer
import numpy as np
from sklearn.metrics.pairwise import cosine_similarity
from langdetect import detect, detect_langs
from langdetect.lang_detect_exception import LangDetectException
import logging
import re

# Configure logging
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = Flask(__name__)
CORS(app)

# Load the model once at startup
logger.info("Loading all-MiniLM-L6-v2 model...")
model = SentenceTransformer('all-MiniLM-L6-v2')
logger.info("Model loaded successfully!")

def split_into_chunks(text, chunk_size=500):
    """
    Split text into chunks of approximately chunk_size words
    Returns list of (chunk_text, start_position, end_position)
    """
    # Split by sentences to preserve meaning
    sentences = re.split(r'[.!?]+', text)

    chunks = []
    current_chunk = []
    current_length = 0
    current_start = 0

    for sentence in sentences:
        sentence = sentence.strip()
        if not sentence:
            continue

        words = sentence.split()
        sentence_length = len(words)

        if current_length + sentence_length > chunk_size and current_chunk:
            # Save current chunk
            chunk_text = ' '.join(current_chunk)
            chunks.append({
                'text': chunk_text,
                'start': current_start,
                'end': current_start + len(chunk_text),
                'word_count': current_length
            })

            # Start new chunk
            current_chunk = [sentence]
            current_start = current_start + len(chunk_text)
            current_length = sentence_length
        else:
            current_chunk.append(sentence)
            current_length += sentence_length

    # Add last chunk
    if current_chunk:
        chunk_text = ' '.join(current_chunk)
        chunks.append({
            'text': chunk_text,
            'start': current_start,
            'end': current_start + len(chunk_text),
            'word_count': current_length
        })

    return chunks

@app.route('/health', methods=['GET'])
def health_check():
    """Health check endpoint"""
    return jsonify({"status": "healthy", "model": "all-MiniLM-L6-v2"}), 200

@app.route('/embed', methods=['POST'])
def get_embedding():
    """Generate embedding for a single text"""
    try:
        data = request.get_json()

        if not data or 'text' not in data:
            return jsonify({"error": "Missing 'text' field in request"}), 400

        text = data['text']

        if not text or not text.strip():
            return jsonify({"error": "Text cannot be empty"}), 400

        embedding = model.encode(text)
        embedding_list = embedding.tolist()

        logger.info(f"Generated embedding for text of length {len(text)}")

        return jsonify({"embedding": embedding_list}), 200

    except Exception as e:
        logger.error(f"Error in /embed: {str(e)}")
        return jsonify({"error": str(e)}), 500

@app.route('/similarity', methods=['POST'])
def calculate_similarity():
    """Calculate cosine similarity between two embeddings"""
    try:
        data = request.get_json()

        if not data or 'embedding1' not in data or 'embedding2' not in data:
            return jsonify({"error": "Missing embedding fields"}), 400

        emb1 = np.array(data['embedding1']).reshape(1, -1)
        emb2 = np.array(data['embedding2']).reshape(1, -1)

        similarity = cosine_similarity(emb1, emb2)[0][0]
        similarity_score = float(similarity)

        logger.info(f"Calculated similarity: {similarity_score:.4f}")

        return jsonify({"similarity": similarity_score}), 200

    except Exception as e:
        logger.error(f"Error in /similarity: {str(e)}")
        return jsonify({"error": str(e)}), 500

@app.route('/batch-similarity', methods=['POST'])
def calculate_batch_similarity():
    """Calculate cosine similarity between one query and multiple database embeddings"""
    try:
        data = request.get_json()

        if not data or 'queryEmbedding' not in data or 'databaseEmbeddings' not in data:
            return jsonify({"error": "Missing required fields"}), 400

        query_emb = np.array(data['queryEmbedding']).reshape(1, -1)
        db_embeddings = np.array(data['databaseEmbeddings'])

        if db_embeddings.size == 0:
            return jsonify({"similarities": []}), 200

        similarities = cosine_similarity(query_emb, db_embeddings)[0]
        similarities_list = [float(sim) for sim in similarities]

        logger.info(f"Calculated batch similarities: {len(similarities_list)} comparisons")

        return jsonify({"similarities": similarities_list}), 200

    except Exception as e:
        logger.error(f"Error in /batch-similarity: {str(e)}")
        return jsonify({"error": str(e)}), 500

@app.route('/detailed-similarity', methods=['POST'])
def detailed_similarity_analysis():
    """
    IMPROVED: Perform detailed chunk-by-chunk similarity analysis with best-match strategy
    Expected JSON: {
        "text1": "full text of document 1",
        "text2": "full text of document 2",
        "chunkSize": 500 (optional, default 500 words),
        "threshold": 0.75 (optional, default 0.75)
    }
    """
    try:
        data = request.get_json()

        if not data or 'text1' not in data or 'text2' not in data:
            return jsonify({"error": "Missing text1 or text2"}), 400

        text1 = data['text1']
        text2 = data['text2']
        chunk_size = data.get('chunkSize', 500)
        threshold = data.get('threshold', 0.75)  # Stricter default threshold

        # Split both texts into chunks
        chunks1 = split_into_chunks(text1, chunk_size)
        chunks2 = split_into_chunks(text2, chunk_size)

        logger.info(f"Text1 split into {len(chunks1)} chunks")
        logger.info(f"Text2 split into {len(chunks2)} chunks")

        # Generate embeddings for all chunks
        embeddings1 = [model.encode(chunk['text']) for chunk in chunks1]
        embeddings2 = [model.encode(chunk['text']) for chunk in chunks2]

        # For each chunk in text1, find the BEST matching chunk in text2
        detailed_matches = []
        all_best_similarities = []

        for i, (chunk1, emb1) in enumerate(zip(chunks1, embeddings1)):
            best_similarity = 0
            best_match_idx = -1
            best_chunk2 = None

            emb1_reshaped = emb1.reshape(1, -1)

            # Find best match in text2
            for j, (chunk2, emb2) in enumerate(zip(chunks2, embeddings2)):
                emb2_reshaped = emb2.reshape(1, -1)
                similarity = cosine_similarity(emb1_reshaped, emb2_reshaped)[0][0]

                if similarity > best_similarity:
                    best_similarity = similarity
                    best_match_idx = j
                    best_chunk2 = chunk2

            all_best_similarities.append(float(best_similarity))

            # Only include matches above threshold
            if best_similarity >= threshold and best_chunk2:
                # Calculate position difference (0 = same position, 1 = opposite ends)
                position_diff = abs(i/len(chunks1) - best_match_idx/len(chunks2))

                detailed_matches.append({
                    'text1Chunk': chunk1['text'][:500],  # Limit preview length
                    'text2Chunk': best_chunk2['text'][:500],
                    'similarity': float(best_similarity),
                    'position1': {
                        'start': chunk1['start'],
                        'end': chunk1['end'],
                        'chunkIndex': i,
                        'relativePosition': i / len(chunks1)  # 0 to 1
                    },
                    'position2': {
                        'start': best_chunk2['start'],
                        'end': best_chunk2['end'],
                        'chunkIndex': best_match_idx,
                        'relativePosition': best_match_idx / len(chunks2)
                    },
                    'positionDifference': position_diff,
                    'wordCount1': chunk1['word_count'],
                    'wordCount2': best_chunk2['word_count']
                })

        # Sort by similarity (highest first)
        detailed_matches.sort(key=lambda x: x['similarity'], reverse=True)

        # Calculate overall similarity (average of all best matches)
        overall_similarity = np.mean(all_best_similarities) if all_best_similarities else 0.0

        # Also calculate max similarity for reference
        max_similarity = max(all_best_similarities) if all_best_similarities else 0.0

        logger.info(f"Found {len(detailed_matches)} similar chunk pairs above threshold {threshold}")
        logger.info(f"Average similarity: {overall_similarity:.4f}")
        logger.info(f"Max similarity: {max_similarity:.4f}")

        return jsonify({
            'overallSimilarity': max_similarity,  # Keep this as max for your current UI
            'averageSimilarity': overall_similarity,  # Add average for reference
            'maxSimilarity': max_similarity,
            'totalComparisons': len(chunks1),  # Number of chunks compared
            'matchesFound': len(detailed_matches),
            'totalChunksText1': len(chunks1),
            'totalChunksText2': len(chunks2),
            'threshold': threshold,
            'chunks': detailed_matches
        }), 200

    except Exception as e:
        logger.error(f"Error in /detailed-similarity: {str(e)}")
        return jsonify({"error": str(e)}), 500

@app.route('/detect-language', methods=['POST'])
def detect_language():
    """Detect the language of the provided text"""
    try:
        data = request.get_json()

        if not data or 'text' not in data:
            return jsonify({"error": "Missing 'text' field in request"}), 400

        text = data['text']

        if not text or len(text.strip()) < 10:
            return jsonify({
                'error': 'Text too short for language detection (minimum 10 characters)'
            }), 400

        lang_probs = detect_langs(text)
        detected_lang = lang_probs[0].lang
        confidence = lang_probs[0].prob

        logger.info(f"Detected language: {detected_lang} (confidence: {confidence:.2f})")

        return jsonify({
            'detectedLanguage': detected_lang,
            'confidence': confidence
        }), 200

    except LangDetectException as e:
        logger.error(f"Language detection failed: {str(e)}")
        return jsonify({'error': f'Language detection failed: {str(e)}'}), 500
    except Exception as e:
        logger.error(f"Error in /detect-language: {str(e)}")
        return jsonify({"error": str(e)}), 500

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5003, debug=True)