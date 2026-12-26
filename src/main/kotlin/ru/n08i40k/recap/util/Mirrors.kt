package ru.n08i40k.recap.util

import org.telegram.ui.Components.FireworksOverlay
import org.telegram.ui.Components.Premium.PremiumPreviewBottomSheet
import ru.n08i40k.reflection.generator.Getter
import ru.n08i40k.reflection.generator.Mirror
import ru.n08i40k.reflection.generator.Setter

@Mirror(PremiumPreviewBottomSheet::class)
interface PremiumPreviewBottomSheetMirror {
    @Getter
    @Setter
    val fireworksOverlay: Any?

    @Getter
    val buttonContainer: Any?

    @Getter
    @Setter
    val starParticlesView: Any?

    @Getter
    val iconTextureView: Any?
}

@Mirror(FireworksOverlay::class)
interface FireworksOverlayMirror {
    @Getter
    val paint: Any?

    @Getter
    val colors: Any?
}
