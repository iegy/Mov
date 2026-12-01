import sys, os, time, inspect, onnx
from onnxruntime.quantization import matmul_nbits_quantizer as q
D = sys.argv[4]
bits, block, tag = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3]
print("DefaultWeightOnlyQuantConfig params:", list(inspect.signature(q.DefaultWeightOnlyQuantConfig.__init__).parameters), flush=True)
for nm in ("coreA", "coreB"):
    t0 = time.time()
    m = onnx.load(f"{D}/{nm}_fp32.onnx")
    excl = ["/audio_heads/MatMul"] if nm == "coreB" else []
    kw = dict(block_size=block, is_symmetric=True)
    if len(sys.argv) > 5: kw["accuracy_level"] = int(sys.argv[5])
    if "bits" in inspect.signature(q.DefaultWeightOnlyQuantConfig.__init__).parameters: kw["bits"] = bits
    cfg = q.DefaultWeightOnlyQuantConfig(**kw)
    quant = q.MatMulNBitsQuantizer(m, algo_config=cfg, nodes_to_exclude=excl)
    quant.process()
    quant.model.save_model_to_file(f"{D}/{nm}_{tag}.onnx", True)
    sz = sum(os.path.getsize(f"{D}/{f}") for f in os.listdir(D) if f.startswith(f"{nm}_{tag}"))
    print(f"{nm}_{tag}: {sz/1e6:.0f} MB in {time.time()-t0:.0f}s", flush=True)
    del m, quant
