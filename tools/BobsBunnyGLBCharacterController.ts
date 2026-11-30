import * as THREE from 'three';

export type BobsPoseState =
  | 'idle'
  | 'run'
  | 'jump'
  | 'fall_glide'
  | 'dash_slam'
  | 'hit_stagger'
  | 'victory';

export class BobsBunnyGLBCharacterController {
  public readonly root: THREE.Group;
  private readonly mixer: THREE.AnimationMixer;
  private readonly actions = new Map<string, THREE.AnimationAction>();
  private activeAction: THREE.AnimationAction | null = null;
  private secondaryBones: THREE.Object3D[] = [];
  private rimUniforms: Array<{ value: THREE.Color }> = [];

  constructor(gltfScene: THREE.Group, animations: THREE.AnimationClip[]) {
    this.root = gltfScene;
    this.mixer = new THREE.AnimationMixer(this.root);

    for (const clip of animations) {
      const key = clip.name.trim().toLowerCase();
      this.actions.set(key, this.mixer.clipAction(clip));
    }

    this.root.traverse((obj) => {
      const lower = obj.name.toLowerCase();
      if (
        obj instanceof THREE.Bone &&
        (lower.includes('scarf') || lower.includes('ear') || lower.includes('tail') || lower.includes('cape') || lower.includes('fin') || lower.includes('visor'))
      ) {
        this.secondaryBones.push(obj);
      }

      if (obj instanceof THREE.Mesh && obj.material instanceof THREE.MeshStandardMaterial) {
        obj.castShadow = true;
        obj.receiveShadow = true;
        const rimColor = { value: new THREE.Color(0x38bdf8) };
        this.rimUniforms.push(rimColor);

        obj.material.onBeforeCompile = (shader) => {
          shader.uniforms.uBobsRimColor = rimColor;
          shader.fragmentShader = shader.fragmentShader
            .replace(
              '#include <common>',
              `#include <common>\nuniform vec3 uBobsRimColor;`
            )
            .replace(
              '#include <dithering_fragment>',
              `
              float rimTerm = pow(1.0 - max(dot(normalize(vNormal), normalize(vViewPosition)), 0.0), 3.0);
              gl_FragColor.rgb += uBobsRimColor * rimTerm * 0.42;
              #include <dithering_fragment>
              `
            );
        };
        obj.material.customProgramCacheKey = () => 'bobs_hero_rim_v1';
      }
    });
  }

  public crossFadeState(state: BobsPoseState, fadeSec = 0.14): void {
    const next = this.actions.get(state) ?? this.actions.get('idle');
    if (!next || next === this.activeAction) return;
    next.reset().fadeIn(fadeSec).play();
    this.activeAction?.fadeOut(fadeSec);
    this.activeAction = next;

    const tint =
      state === 'dash_slam'
        ? 0xfacc15
        : state === 'hit_stagger'
          ? 0xf43f5e
          : 0x38bdf8;
    for (const u of this.rimUniforms) u.value.setHex(tint);
  }

  public stepFixed60Hz(tick: number, velocityX: number, velocityY: number): void {
    this.mixer.update(1 / 60);
    // Deterministic 60 Hz secondary-motion sway on scarf, ears, tail, fins, and cape bones
    for (let i = 0; i < this.secondaryBones.length; i++) {
      const bone = this.secondaryBones[i];
      const dragX = Math.max(-0.42, Math.min(0.42, -velocityX * 0.045));
      const dragY = Math.max(-0.35, Math.min(0.35, velocityY * 0.03));
      const flutter = Math.sin(tick * 0.18 + i * 0.9) * 0.06;
      bone.rotation.x = dragY + flutter;
      bone.rotation.z = dragX * (1 + i * 0.15);
    }
  }
}
