import * as THREE from 'three';

export type BobsPoseState =
  | 'ability_cast'
  | 'attack_1'
  | 'attack_2'
  | 'attack_3'
  | 'breathing'
  | 'defeat'
  | 'dodge'
  | 'fall'
  | 'heavy_strike'
  | 'hit_reaction'
  | 'idle'
  | 'jump'
  | 'landing'
  | 'parry'
  | 'roar'
  | 'run'
  | 'sprint'
  | 'victory'
  | 'walk'
  | 'fall_glide'
  | 'dash_slam'
  | 'hit_stagger';

export type BobsMorphName = 'blink' | 'snarl' | 'roar' | 'pain' | 'focus';

export type BobsSocketName =
  | 'socket_head'
  | 'socket_hitbox_L'
  | 'socket_weapon_L'
  | 'socket_hitbox_R'
  | 'socket_weapon_R'
  | 'socket_relic';

export type BobsEntityRole = 'hero' | 'villain' | 'boss';

export const BOBS_UNIVERSE_ASSET_MANIFEST = {
  heroes: [
    'bobs_bunny',
    'golden24k_bobs',
    'brick_badger',
    'roxy_sparks',
    'sidekick_drone',
    'volt_vixen',
  ],
  villains: [
    'don_foxone',
    'sly_scout_fox',
    'wrench_fox',
    'empress_bunzilla',
    'great_furtini',
    'zephyr_drone_boss',
  ],
  worlds: [
    'world_01_new_carrot_city',
    'world_02_san_francis_kale',
    'world_03_toky_oat',
    'world_04_rome_aine',
    'world_05_lond_onion',
    'world_06_mount_vesuvi_apple',
    'world_07_rio_de_jalapeno',
    'world_08_chicag_artichoke',
    'world_09_cosmic_hare_fortress',
    'world_10_golden_world',
  ],
} as const;

const SECONDARY_BONE_KEYWORDS = [
  'scarf',
  'ear',
  'tail',
  'cape',
  'fin',
  'visor',
  'crown',
  'hat',
  'wrench',
  'pauldron',
  'halo',
];

export class BobsBunnyGLBCharacterController {
  public readonly root: THREE.Group;
  public readonly role: BobsEntityRole;
  private readonly mixer: THREE.AnimationMixer;
  private readonly actions = new Map<string, THREE.AnimationAction>();
  private activeAction: THREE.AnimationAction | null = null;
  private secondaryBones: THREE.Object3D[] = [];
  private morphMeshes: THREE.Mesh[] = [];
  private rimUniforms: Array<{ value: THREE.Color }> = [];

  constructor(gltfScene: THREE.Group, animations: THREE.AnimationClip[], role: BobsEntityRole = 'hero') {
    this.root = gltfScene;
    this.role = role;
    this.mixer = new THREE.AnimationMixer(this.root);

    for (const clip of animations) {
      const key = clip.name.trim().toLowerCase();
      this.actions.set(key, this.mixer.clipAction(clip));
    }

    const baseHex = role === 'boss' ? 0xf43f5e : role === 'villain' ? 0xc084fc : 0x38bdf8;

    this.root.traverse((obj) => {
      const lower = obj.name.toLowerCase();
      if (obj instanceof THREE.Bone && SECONDARY_BONE_KEYWORDS.some((kw) => lower.includes(kw))) {
        this.secondaryBones.push(obj);
      }

      if (obj instanceof THREE.Mesh) {
        if (obj.morphTargetDictionary && obj.morphTargetInfluences) {
          this.morphMeshes.push(obj);
        }
        if (obj.material instanceof THREE.MeshStandardMaterial) {
          obj.castShadow = true;
          obj.receiveShadow = true;
          const rimColor = { value: new THREE.Color(baseHex) };
          this.rimUniforms.push(rimColor);

          obj.material.onBeforeCompile = (shader) => {
            shader.uniforms.uBobsRimColor = rimColor;
            shader.fragmentShader = shader.fragmentShader
              .replace('#include <common>', `#include <common>\nuniform vec3 uBobsRimColor;`)
              .replace(
                '#include <dithering_fragment>',
                `
                float rimTerm = pow(1.0 - max(dot(normalize(vNormal), normalize(vViewPosition)), 0.0), 3.0);
                gl_FragColor.rgb += uBobsRimColor * rimTerm * 0.42;
                #include <dithering_fragment>
                `
              );
          };
          obj.material.customProgramCacheKey = () => `bobs_rim_v2_${role}`;
        }
      }
    });
  }

  public crossFadeState(state: BobsPoseState, fadeSec = 0.14): void {
    const next = this.actions.get(state) ?? this.actions.get('idle');
    if (!next || next === this.activeAction) return;
    next.reset().fadeIn(fadeSec).play();
    this.activeAction?.fadeOut(fadeSec);
    this.activeAction = next;

    const restHex = this.role === 'boss' ? 0xf43f5e : this.role === 'villain' ? 0xc084fc : 0x38bdf8;
    const tint =
      state === 'dash_slam' || state === 'heavy_strike'
        ? 0xfacc15
        : state === 'hit_stagger' || state === 'hit_reaction'
        ? 0xff3b5c
        : restHex;
    for (const u of this.rimUniforms) u.value.setHex(tint);
  }

  public setMorphWeight(name: BobsMorphName, weight: number): void {
    const clamped = Math.max(0, Math.min(1, weight));
    for (const mesh of this.morphMeshes) {
      const idx = mesh.morphTargetDictionary?.[name];
      if (idx !== undefined && mesh.morphTargetInfluences) {
        mesh.morphTargetInfluences[idx] = clamped;
      }
    }
  }

  public getSocket(name: BobsSocketName): THREE.Object3D | undefined {
    return this.root.getObjectByName(name);
  }

  public stepFixed60Hz(tick: number, velocityX: number, velocityY: number): void {
    this.mixer.update(1 / 60);
    // Deterministic 60 Hz secondary-motion sway on scarf, ears, tail, fins, cape, crown, pauldrons, and hat bones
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
