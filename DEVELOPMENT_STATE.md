# Pekmen ONE geliştirme durumu

## Faz 1 · V2.2 stabilizasyonu

- Dal `codex/pekmen-one-v2`. Son kaynak commit'i `a5cba2d`, başlangıç hotfix'i `3f5acd4`.
- APK doğrulaması birinci taraf DEX sınıflarını, imzayı ve SHA-256'yı kontrol ediyor. ADB smoke testi kurulmuş debug paketini beklenen APK ile eşleştirebiliyor. Python regresyonu 3/3 geçti.
- PostgreSQL 18.3 üzerinde iki boş sentetik veritabanında dokuz migration ve beş SQL testi geçti. Eski otomatik API grant'leriyle hata düzeltmeden önce yeniden üretildi. Test rolünde RLS'nin etkinliği ayrıca doğrulandı.
- Staging betiği bir yazma yapmadan önce iki ayrı hesabı doğruluyor. Çevrimdışı test geçti. Çıkışta bekleyen senkronizasyon değişiklikleri için TR/EN uyarısının iki Compose testi geçti.
- Recovery istemcisi v2'ye bağlı. Büyük istekler bölünüyor ve doğrulama hatasından sonra eşitleme yeniden denenebiliyor. JSON dışa aktarma Room okuma işlemi kullanıyor. Geri yükleme tercihleri tek DataStore yazımıyla uygulanıyor. Hatırlatıcı planlama hatası geri yükleme sonucunda ayrı bildirilir.
- Her iki eşitleme bayrağıyla Android derlemesi, testler, Lint, Detekt, lisans, manifest ve Gitleaks geçti. Her pakette 1.668 sınıf ve imza doğrulandı. Ana koşularda 121 test geçti. Yapılandırma şartlı `AccountGateLaunchTest` boş Supabase ayarlarıyla ayrı koşuda geçti.
- Yerel ortam PostgreSQL dinleme soketlerini açamadı. SQL testleri tek işlemli PostgreSQL kipinde çalıştı. Eşzamanlı `pgbench`, Supabase/PostgREST ve gerçek cihaz kabulü bekliyor.
- Aktif sonraki iş, uzak görev değişikliğinde hatırlatıcıların uzlaştırılması (PO-SYNC-08). Ardından Room ile DataStore arasında kesinti sonrası tutarlılık, ağ kaybı ve hesap değiştirme senaryoları, hesap silme akışı (KAR-07) ve V2.2 ürün kabulü geliyor. V2.3 öğrenme modeli Faz 1'den sonra.
- Bekleyen onaylar, gerçek cihazda yeni APK kurulumu, canlı Supabase migration ve GitHub push. Staging kabulü için izole hedef ve sentetik hesaplar gerekiyor.
