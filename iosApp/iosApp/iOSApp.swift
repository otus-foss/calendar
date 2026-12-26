import Shared
import SwiftUI

@main
struct OtusApp: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .preferredColorScheme(.dark)
                .onOpenURL { url in
                    MainViewControllerKt.openCalendarFile(url: url)
                }
                .onChange(of: scenePhase) { phase in
                    let visibility = MainViewControllerKt.calendarVisibility()
                    if phase == .background {
                        visibility.hide()
                    } else {
                        visibility.show()
                    }
                }
        }
    }
}
