"""Save the embedding tables that live outside the ONNX graphs.
usage: export_embeddings.py <voicetut_dir> <out_dir>"""
import sys, os
import numpy as np, torch
torch.set_num_threads(2)
from omnivoice.models.omnivoice import OmniVoice

OUT = sys.argv[2]
os.makedirs(OUT, exist_ok=True)
model = OmniVoice.from_pretrained(sys.argv[1], device_map="cpu", dtype=torch.float32).eval()
np.save(f"{OUT}/text_embed_fp16.npy", model.llm.get_input_embeddings().weight.detach().half().numpy())
np.save(f"{OUT}/audio_embed_fp32.npy", model.audio_embeddings.weight.detach().numpy())
np.save(f"{OUT}/codebook_offsets.npy", model.codebook_layer_offsets.detach().numpy())
