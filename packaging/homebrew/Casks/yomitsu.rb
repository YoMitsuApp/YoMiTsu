cask "yomitsu" do
  version "5.3.0"
  sha256 "89c98143da686836fbbcb809e4a849b5b947f1b287719ca8bcee02656b6c1ca7"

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
