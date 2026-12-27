// Unpacks the app's models so that Blender can open them.
import {mkdirSync} from 'fs';mkdirSync(new URL('glb',import.meta.url),{recursive:true});
import {NodeIO} from '@gltf-transform/core';import {ALL_EXTENSIONS} from '@gltf-transform/extensions';import {dequantize,uninstance} from '@gltf-transform/functions';import {MeshoptDecoder,MeshoptEncoder} from 'meshoptimizer';import {readdirSync} from 'fs';
await MeshoptDecoder.ready;const io=new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({'meshopt.decoder':MeshoptDecoder,'meshopt.encoder':MeshoptEncoder});
const S=new URL('../../app/src/main/assets/equipment/',import.meta.url).pathname;
for(const f of readdirSync(S).filter(f=>f.endsWith('.glb'))){const d=await io.read(S+f);await d.transform(uninstance(),dequantize());for(const e of d.getRoot().listExtensionsUsed())if(/meshopt|quantization|instancing/i.test(e.extensionName))e.dispose();await io.write(new URL('glb/'+f,import.meta.url).pathname,d);console.log(f,d.getRoot().listMaterials().map(m=>m.getName()+':'+m.getBaseColorFactor().map(x=>x.toFixed(2))+(m.getBaseColorTexture()?'T':'')).join(' | ').slice(0,300))}
