# Aplikasi Printer Thermal Android (Siap Build GitHub Actions)

Proyek ini siap langsung di-push ke GitHub untuk menghasilkan file `.apk` secara otomatis via GitHub Actions.

## Cara Build via CMD & GitHub

1. Ekstrak folder ini, lalu buka **CMD** di dalam folder proyek.
2. Inisialisasi Git dan push ke repositori GitHub Anda:
   ```cmd
   git init
   git add .
   git commit -m "Initial thermal printer APK project"
   git branch -M main
   git remote add origin https://github.com/USERNAME/NAMA_REPO.git
   git push -u origin main
   ```
3. Buka repositori di GitHub -> tab **Actions** -> klik workflow **Build Android APK**.
4. Setelah selesai (status hijau), unduh file **thermal-printer-debug-apk** di bagian **Artifacts**, ekstrak, dan instal `app-debug.apk` di HP Android.
"# printer" 
