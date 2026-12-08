import SwiftUI
import SceneKit
import GLTFKit2
#if os(macOS)
import AppKit
#endif

private enum CarrotSoundFX {
    static func play(muted: Bool, isFinale: Bool = false) {
        guard !muted else { return }
        #if os(macOS)
        let soundName = NSSound.Name(isFinale ? "Glass" : "Pop")
        NSSound(named: soundName)?.play()
        #endif
    }
}

@main
struct BobsBunnyCarrotCityAppleApp: App {
    var body: some Scene {
        WindowGroup("Bob's Bunny: Carrot City — Apple Edition") {
            BobsBunnyAppleRootView()
                .preferredColorScheme(.dark)
        }
    }
}

struct BobsBunnyAppleRootView: View {
    @AppStorage("bb_carrots_v1") private var totalCarrots: Int = 95
    @AppStorage("bb_shards_v1") private var totalShards: Int = 3
    @AppStorage("bb_peak_rank_v1") private var savedPeakRank: String = "D"
    @AppStorage("bb_sfx_muted_v1") private var sfxMuted: Bool = false

    @State private var selectedHero: PlayableHero = BobsBunnyAppleRootView.initialHero
    @State private var selectedStage: CarrotStageDescriptor = CarrotCityCatalog.stages[0]
    @State private var styleEngine = CarrotStyleComboEngine()
    @State private var swagMeter: Double = 0.55
    @State private var stageProgress: Double = 0.25
    @State private var runnerBobPhase: Double = 0
    @State private var lastActionBanner: String = "Tap any Legend Move or press buttons to chain combos & fill Swag!"
    @State private var styleScoreDisplay: Int = 0
    @State private var styleRankCodeDisplay: String = "D"
    @State private var styleRankTitleDisplay: String = "Warmup Hop"

    private static var initialHero: PlayableHero {
        #if DEBUG
        if let value = ProcessInfo.processInfo.environment["CARROT_CITY_QA_HERO"],
           let hero = PlayableHero(rawValue: value) {
            return hero
        }
        #endif
        return .bobsBunny
    }

    private func hopBoost() {
        swagMeter = min(1.0, swagMeter + 0.12)
        stageProgress = min(0.86, stageProgress + 0.06)
        runnerBobPhase += 1.2
        CarrotSoundFX.play(muted: sfxMuted)
        syncState("Turbo hop boost engaged! Swag \(Int(swagMeter * 100))%.")
    }

    private var finaleReady: Bool {
        styleEngine.canTriggerFinale(swagMeter: swagMeter)
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 0.08, green: 0.05, blue: 0.17), Color(red: 0.03, green: 0.04, blue: 0.09)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    headerHUD
                    stageCanvasCard
                    heroAndWorldSelectors
                    legendStyleDeck
                }
                .padding(16)
            }
        }
        #if os(macOS)
        .frame(minWidth: 960, minHeight: 680)
        #endif
    }

    private var headerHUD: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("BOB'S BUNNY: CARROT CITY")
                        .font(.system(size: 18, weight: .black, design: .rounded))
                        .foregroundStyle(Color(red: 1.0, green: 0.84, blue: 0.0))
                    Text("\(selectedStage.code) • \(selectedStage.title) (World \(selectedStage.worldNumber))")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(Color(red: 0.0, green: 0.90, blue: 1.0))
                }
                Spacer()
                HStack(spacing: 10) {
                    badgePill("🥕 \(totalCarrots)", tint: .orange)
                    badgePill("🌟 \(totalShards)", tint: .yellow)
                    badgePill("\(styleRankCodeDisplay) • \(styleScoreDisplay) PTS", tint: .purple)
                    badgePill("Peak \(savedPeakRank)", tint: .mint)
                    Button {
                        sfxMuted.toggle()
                        lastActionBanner = sfxMuted ? "Sound FX muted (M)." : "Sound FX enabled (M)."
                        CarrotSoundFX.play(muted: sfxMuted)
                    } label: {
                        Text(sfxMuted ? "🔇 SFX OFF (M)" : "🔊 SFX ON (M)")
                            .font(.system(size: 10.5, weight: .bold, design: .monospaced))
                            .padding(.horizontal, 8).padding(.vertical, 4)
                            .background((sfxMuted ? Color.gray : Color.cyan).opacity(0.24), in: Capsule())
                            .foregroundStyle(sfxMuted ? .white.opacity(0.75) : .cyan)
                    }
                    .buttonStyle(.plain)
                    .keyboardShortcut("m", modifiers: [])
                    .accessibilityLabel("Toggle sound effects mute")
                }
            }
            Text(lastActionBanner)
                .font(.system(size: 11.5, design: .monospaced))
                .foregroundStyle(.white.opacity(0.85))
                .accessibilityLabel("Stage status: \(lastActionBanner)")
        }
        .padding(12)
        .background(Color.black.opacity(0.45), in: RoundedRectangle(cornerRadius: 12))
    }

    private var stageCanvasCard: some View {
        VStack(spacing: 8) {
            CarrotCityHeroStage(hero: selectedHero, progress: stageProgress, action: runnerBobPhase)
                .id(selectedHero)
                .frame(height: 250)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                #if DEBUG
                .task {
                    guard ProcessInfo.processInfo.environment["CARROT_CITY_QA_HOP"] == "1" else { return }
                    do {
                        try await Task.sleep(nanoseconds: 3_000_000_000)
                        hopBoost()
                    } catch {
                        // The stage was removed before the QA action could run.
                    }
                }
                #endif

            HStack(spacing: 12) {
                Text("SWAG \(Int(swagMeter * 100))% • \(styleRankTitleDisplay)")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundStyle(.white.opacity(0.9))
                ProgressView(value: swagMeter)
                    .tint(finaleReady ? .yellow : .cyan)
                Button("Hop Boost (Space)", action: hopBoost)
                .buttonStyle(.borderedProminent)
                .keyboardShortcut(.space, modifiers: [])
                .accessibilityLabel("Hop boost forward")

                Button("Reset Run") {
                    styleEngine.reset()
                    swagMeter = 0.55
                    stageProgress = 0.25
                    syncState("Style chain reset for fresh run.")
                }
                .buttonStyle(.bordered)
                .accessibilityLabel("Reset current style run")
            }
        }
        .padding(12)
        .background(Color.black.opacity(0.35), in: RoundedRectangle(cornerRadius: 12))
    }

    private var heroAndWorldSelectors: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("SELECT HERO (6 CANONICAL ALLIES)")
                .font(.system(size: 10.5, weight: .heavy, design: .monospaced))
                .foregroundStyle(.yellow)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(PlayableHero.allCases) { hero in
                        let picked = selectedHero == hero
                        Button(hero.displayName) {
                            selectedHero = hero
                            lastActionBanner = "\(hero.displayName) active — Special: \(hero.specialMoveLabel)"
                        }
                        .buttonStyle(.plain)
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 10).padding(.vertical, 6)
                        .background(picked ? hero.accentColor : Color.white.opacity(0.10), in: Capsule())
                        .foregroundStyle(picked ? .black : .white)
                        .accessibilityLabel("Select Hero \(hero.displayName)")
                    }
                }
            }

            Text("11 WORLDS / 20 STAGES")
                .font(.system(size: 10.5, weight: .heavy, design: .monospaced))
                .foregroundStyle(.cyan)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(CarrotCityCatalog.stages) { stage in
                        let active = selectedStage.id == stage.id
                        Button("\(stage.code) \(stage.title)") {
                            selectedStage = stage
                            stageProgress = 0.18
                            lastActionBanner = "Entered \(stage.code): \(stage.title) (Par \(stage.parTimeSeconds)s)"
                        }
                        .buttonStyle(.plain)
                        .font(.system(size: 10.5, weight: .bold))
                        .padding(.horizontal, 9).padding(.vertical, 5)
                        .background(active ? Color.cyan : Color.white.opacity(0.08), in: Capsule())
                        .foregroundStyle(active ? .black : .white)
                    }
                }
            }
        }
        .padding(12)
        .background(Color.black.opacity(0.35), in: RoundedRectangle(cornerRadius: 12))
    }

    private var legendStyleDeck: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("CARROT-STYLE LEGEND MOVE DECK")
                .font(.system(size: 10.5, weight: .heavy, design: .monospaced))
                .foregroundStyle(.purple)

            HStack(spacing: 8) {
                ForEach(CarrotLegendMove.allCases) { move in
                    legendStyleButton(for: move)
                }
            }
        }
        .padding(12)
        .background(Color.black.opacity(0.35), in: RoundedRectangle(cornerRadius: 12))
    }

    private func handleStyleMove(_ move: CarrotLegendMove) {
        let isFinale = move == .carrotCrownFinale
        let res = styleEngine.recordMove(move, swagMeter: swagMeter)
        if res.accepted {
            CarrotSoundFX.play(muted: sfxMuted, isFinale: isFinale)
            totalCarrots += res.bonusCarrots
            if isFinale { totalShards += 1 }
            swagMeter = min(1.0, swagMeter + 0.10)
            stageProgress = min(0.86, stageProgress + 0.08)
            runnerBobPhase += 0.9
            if styleEngine.peakRank.rawValue != savedPeakRank &&
                styleEngine.peakRank >= (CarrotStyleRank(rawValue: savedPeakRank) ?? .d) {
                savedPeakRank = styleEngine.peakRank.rawValue
            }
            syncState("\(move.displayName)! +\(res.pointsEarned) PTS, +\(res.bonusCarrots) 🥕 -> Rank \(res.rank.code)")
        } else {
            syncState(res.reason)
        }
    }

    private func moveShortcutKey(_ move: CarrotLegendMove) -> KeyEquivalent {
        switch move {
        case .earCopterSpin: return "1"
        case .turboBurrowPop: return "2"
        case .carrotRailGrind: return "3"
        case .quakeCarrotSlam: return "4"
        case .carrotCrownFinale: return "5"
        }
    }

    private func legendStyleButton(for move: CarrotLegendMove) -> some View {
        let isFinale = move == .carrotCrownFinale
        let bgColor: Color = isFinale
            ? (finaleReady ? Color.yellow : Color.gray.opacity(0.35))
            : Color.purple.opacity(0.35)
        let fgColor: Color = (isFinale && finaleReady) ? .black : .white
        let idxLabel = moveShortcutKey(move).character

        return Button {
            handleStyleMove(move)
        } label: {
            VStack(spacing: 3) {
                Text("\(move.displayName) [\(String(idxLabel))]")
                    .font(.system(size: 11, weight: .bold))
                Text("+\(move.bonusCarrots) 🥕")
                    .font(.system(size: 9.5, design: .monospaced))
            }
            .padding(.horizontal, 10).padding(.vertical, 8)
            .frame(maxWidth: .infinity)
            .background(bgColor, in: RoundedRectangle(cornerRadius: 9))
            .foregroundStyle(fgColor)
        }
        .buttonStyle(.plain)
        .keyboardShortcut(moveShortcutKey(move), modifiers: [])
        .disabled(isFinale && !finaleReady)
        .accessibilityLabel("Trigger \(move.displayName)")
    }

    private func badgePill(_ label: String, tint: Color) -> some View {
        Text(label)
            .font(.system(size: 11, weight: .bold, design: .monospaced))
            .padding(.horizontal, 8).padding(.vertical, 4)
            .background(tint.opacity(0.22), in: Capsule())
            .foregroundStyle(tint)
    }

    private func syncState(_ message: String) {
        styleScoreDisplay = styleEngine.score
        styleRankCodeDisplay = styleEngine.rank.code
        styleRankTitleDisplay = styleEngine.rank.title
        lastActionBanner = message
    }
}

private struct CarrotCityHeroStage: View {
    let hero: PlayableHero
    let progress: Double
    let action: Double

    @State private var scene: SCNScene?
    @State private var camera: SCNNode?
    @State private var character: SCNNode?
    @State private var animations: [GLTFSCNAnimation] = []
    @State private var errorMessage: String?

    var body: some View {
        Group {
            if let scene, let camera {
                SceneView(scene: scene, pointOfView: camera, options: [.autoenablesDefaultLighting], preferredFramesPerSecond: 60)
                    .accessibilityLabel("\(hero.displayName) 3D stage")
            } else if let errorMessage {
                Label(errorMessage, systemImage: "exclamationmark.triangle")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ProgressView("Loading \(hero.displayName)…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .onAppear(perform: load)
        .onChange(of: progress) { _ in moveCharacter() }
        .onChange(of: action) { _ in play("jump", repeatCount: 1) }
    }

    private var modelPath: String {
        switch hero {
        case .bobsBunny: return "characters/bobs_bunny"
        case .brickBadger: return "characters/brick_badger"
        case .roxySparks: return "characters/roxy_sparks"
        case .goldenBobsChampion: return "characters/golden24k_bobs"
        case .cosmicEmpressBunzilla: return "villains/empress_bunzilla"
        case .reformedDonFoxone: return "villains/don_foxone"
        }
    }

    private func load() {
        guard scene == nil, errorMessage == nil else { return }
        let url = Bundle.main.resourceURL?.appendingPathComponent("models/\(modelPath).glb")
        guard let url, FileManager.default.isReadableFile(atPath: url.path) else {
            errorMessage = "Missing 3D model for \(hero.displayName)."
            return
        }
        GLTFAsset.load(with: url, options: [:]) { _, status, asset, error, _ in
            DispatchQueue.main.async {
                if let error {
                    errorMessage = "Could not load \(hero.displayName): \(error.localizedDescription)"
                } else if status == .complete, let asset {
                    install(asset)
                }
            }
        }
    }

    private func install(_ asset: GLTFAsset) {
        let source = GLTFSCNSceneSource(asset: asset)
        guard let modelScene = source.defaultScene else {
            errorMessage = "No 3D scene for \(hero.displayName)."
            return
        }
        let root = modelScene.rootNode
        var hasSkin = false
        root.enumerateChildNodes { node, _ in
            if node.skinner != nil { hasSkin = true }
        }
        let (min, max) = root.boundingBox
        let height = Float(max.y - min.y)
        guard hasSkin, height.isFinite, height > 0, source.animations.contains(where: { $0.name == "idle" }) else {
            errorMessage = "The 3D model for \(hero.displayName) has no usable animated rig."
            return
        }

        let actor = SCNNode()
        let model = SCNNode()
        for child in root.childNodes { model.addChildNode(child) }
        let scale: Float = 1.7 / height
        model.simdScale = SIMD3(repeating: scale)
        model.simdPosition = SIMD3(-Float(min.x + max.x) * scale / 2, -Float(min.y) * scale, -Float(min.z + max.z) * scale / 2)
        actor.addChildNode(model)
        root.addChildNode(actor)

        let floor = SCNFloor()
        floor.reflectivity = 0
        let floorNode = SCNNode(geometry: floor)
        floorNode.simdPosition.y = -0.02
        root.addChildNode(floorNode)
        let cameraNode = SCNNode()
        cameraNode.camera = SCNCamera()
        cameraNode.camera?.fieldOfView = 34
        cameraNode.simdPosition = SIMD3(0, 1.5, 5)
        cameraNode.look(at: SCNVector3(0, 0.85, 0))
        root.addChildNode(cameraNode)

        scene = modelScene
        camera = cameraNode
        character = actor
        animations = source.animations
        play("idle", repeatCount: .greatestFiniteMagnitude)
        moveCharacter()
        #if DEBUG
        let receipt = "CARROT_CITY_RIG_LOADED hero=\(hero.rawValue) clips=\(animations.count)\n"
        FileHandle.standardOutput.write(Data(receipt.utf8))
        #endif
    }

    private func moveCharacter() {
        guard let character else { return }
        SCNTransaction.begin()
        SCNTransaction.animationDuration = 0.25
        character.simdPosition.x = Float(progress - 0.5) * 2
        SCNTransaction.commit()
    }

    private func play(_ name: String, repeatCount: CGFloat) {
        guard let root = scene?.rootNode,
              let player = animations.first(where: { $0.name == name })?.animationPlayer else { return }
        let animation = player.animation
        animation.usesSceneTimeBase = false
        animation.repeatCount = repeatCount
        if name == "jump" {
            let heroID = hero.rawValue
            root.animationPlayer(forKey: "idle")?.paused = true
            animation.animationDidStop = { [weak root] _, _, finished in
                if finished {
                    DispatchQueue.main.async {
                        root?.animationPlayer(forKey: "idle")?.paused = false
                        #if DEBUG
                        let receipt = "CARROT_CITY_HOP_COMPLETED hero=\(heroID)\n"
                        FileHandle.standardOutput.write(Data(receipt.utf8))
                        #endif
                    }
                }
            }
        }
        root.removeAnimation(forKey: name)
        root.addAnimationPlayer(player, forKey: name)
        player.play()
    }
}
