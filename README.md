# DonutTools (Fabric, Minecraft 26.2)

## Derleme
- Bilgisayarda: JDK 25 + Gradle 9.5.1 kur, bu klasörde `gradle build`. Jar: `build/libs/`
- Kurmadan: dosyaları GitHub deposuna yükle (.github klasörü dahil), Actions sekmesinden jar'ı indir.

## Kurulum
Fabric Loader 0.19.3+, Fabric API ve jar'ı `mods` klasörüne koy.
Sunucuda `/api` yazıp anahtarını al, sonra `/dt key <anahtar>`.

## CurseForge açıklaması (İngilizce, kopyala)
DonutTools is a client-side Fabric mod for DonutSMP.
- Estimated inventory value, including shulker box contents
- Price tooltips based on recent auction sales
- Session value change and your balance on the HUD
- Price search and manual price overrides

It never clicks, moves items or sends commands for you. It only sends read requests to api.donutsmp.net.
Your API key is stored as plain text in config/donuttools.json; never share that file.
Prices are estimates. Enchanted and renamed items are not priced.
Not affiliated with or approved by DonutSMP or Mojang. Follow the server rules; use at your own risk.
