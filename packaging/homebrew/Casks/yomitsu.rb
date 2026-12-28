cask "yomitsu" do
  version "5.2.0"
  sha256 "a8dc1b118a6baa47a601324f9962044dd47b973abff04ccb6f7acc44e434b135"

  url "https://github.com/YoMitsuApp/YoMiTsu/releases/download/v#{version}/YoMiTsu-macos-arm64-v#{version}.dmg",
      verified: "github.com/YoMitsuApp/YoMiTsu/"
  name "YoMiTsu"
  desc "Unified Reader, Viewer & Tracker for Comics, Novels, Anime, Donghua & Drama"
  homepage "https://yomitsuapp.github.io/"

  depends_on arch: :arm64

  app "YoMiTsu.app"

  zap trash: [
    "~/.yomitsu",
    "~/Library/Application Support/YoMiTsu",
  ]
end
