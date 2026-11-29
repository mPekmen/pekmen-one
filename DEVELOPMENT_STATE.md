# Pekmen ONE geliştirme durumu

## Faz 1 · V2.2 stabilizasyonu

- Dal `codex/pekmen-one-v2`. Faz 1'in son kaynak commit'i `fe6aee1`, başlangıç hotfix'i `3f5acd4`.
- APK doğrulaması birinci taraf DEX sınıflarını, imzayı ve SHA-256'yı kontrol ediyor. ADB smoke testi kurulmuş debug paketini beklenen APK ile eşleştirebiliyor. Python regresyonu 3/3 geçti.
- PostgreSQL 18.3 üzerinde iki boş sentetik veritabanında dokuz migration ve beş SQL testi geçti. Eski otomatik API grant'leriyle hata düzeltmeden önce yeniden üretildi. Test rolünde RLS'nin etkinliği ayrıca doğrulandı.
- Staging betiği bir yazma yapmadan önce iki ayrı hesabı doğruluyor. Çevrimdışı test geçti. Çıkışta bekleyen senkronizasyon değişiklikleri için TR/EN uyarısının iki Compose testi geçti.
- Recovery istemcisi v2'ye bağlı. Büyük istekler bölünüyor ve doğrulama hatasından sonra eşitleme yeniden denenebiliyor. JSON dışa aktarma Room okuma işlemi kullanıyor. Geri yükleme tercihleri tek DataStore yazımıyla uygulanıyor. Hatırlatıcı planlama hatası geri yükleme sonucunda ayrı bildirilir.
- Her iki eşitleme bayrağıyla Android derlemesi, testler, Lint, Detekt, lisans, manifest ve Gitleaks geçti. Her pakette 1.668 sınıf ve imza doğrulandı. Ana koşularda 121 test geçti. Yapılandırma şartlı `AccountGateLaunchTest` boş Supabase ayarlarıyla ayrı koşuda geçti.
- Yerel ortam PostgreSQL dinleme soketlerini açamadı. SQL testleri tek işlemli PostgreSQL kipinde çalıştı. Eşzamanlı `pgbench`, Supabase/PostgREST ve gerçek cihaz kabulü bekliyor.
- Uzak görev değişiklikleri hesap kapsamındaki Room akışından Android alarmlarına yansıyor (PO-SYNC-08). Silinen, taşınan ve kaldırılan alarmlar ile eski alarm teslimi otomatik testte doğrulandı.
- Anlık ve periyodik eşitleme işleri ayrı yönetiliyor. Kesilen çekme, Room'a kaydedilmiş cursor'dan devam ediyor. Çevrimdışı kuyruk, veritabanı yeniden açıldığında aynı hesapta kalıyor. Bu senaryoların yerel regresyonları geçti.
- Room 5, yedek tercihleri için bekleyen bir kayıt ekliyor. İlk tercih yazımı başarısızsa Room işlemi geri alınıyor. Room commit'inden sonraki kesintide tercihler yeniden uygulanıyor. Room geçişi, geri yükleme ve tekrar oynatma testleri geçti. Yedek dosyası formatı aynı.
- Hesap silmenin sunucu akışı için yeniden kimlik doğrulama ve saklama kararları (KAR-07) açık. Harici kabul maddeleri V2.3 geliştirmesini durdurmuyor.
- Bekleyen onaylar, gerçek cihazda yeni APK kurulumu, canlı Supabase migration ve GitHub push. Staging kabulü için izole hedef ve sentetik hesaplar gerekiyor.

## Faz 2 · V2.3 öğrenme

- Ders arşivleme ve geri alma tamamlandı. Arşivlenmiş ders yeni odağa kapalı, geçmişi ve içeriği korunuyor. Hesap izolasyonu, eşitleme kaydı, Türkçe geri alma ve Android kontrolleri geçti. Ana koşu 130 geçti, yapılandırmaya bağlı 1 atlandı. APK paketi 1.697 çalışma zamanı sınıfı ve imza doğrulamasından geçti.
- İsteğe bağlı Almanca şablonu A1–C2 hedefiyle altı çalışma konusu oluşturuyor. Konular mevcut beceri izleme denetimiyle seçilebiliyor. Hesap izolasyonu, kısmi yazımda rollback ve hedef seviyesi Compose testleri geçti.
- Öğrenme'den Planlayıcı'ya geçiş ders seçili yeni görev taslağını açıyor. Kullanıcı kaydettiğinde ders bağlantısı Room'da korunuyor. Compose/Room akışı dahil Android koşusunda 23 test geçti ve yapılandırmaya bağlı 1 test atlandı. Lint, Detekt, lisans, debug imzası ve 1.702 DEX sınıfı doğrulandı.
- Beceri özetinde seçili dönemden bağımsız toplam net odak ve son çalışma tarihi gösteriliyor. Room sorgusu hesap kapsamını ve etkin gün sınırını koruyor. Android/JVM paketinde 134 test geçti, yapılandırmaya bağlı 1 test atlandı. Lint, Detekt, lisans, debug imzası ve 1.708 DEX sınıfı doğrulandı. APK `CLOUD_ENABLED=true`, `SYNC_ENABLED=false` ile üretildi.
- Aktif sonraki iş kullanıcı tarafından değerlendirilen beceri yeterliliği ve günlük/haftalık beceri hedefleri. Ayrıntılı çalışma planları açık.
- Supabase production kurulumu kullanıcı tarafından yürütülüyor. Yeni sunucu migration dosyası `20261129000002_v22_hosted_writer_identity.sql`. Yerel hosted yetki modelinde eski recovery/push RPC'leri `42501` verdi, yeni zincirde iki yetki profilinde testler geçti. Canlıda uygulanması ve PostgREST kabulü bekliyor. Operatör doğrulaması `supabase/verify/hosted_writer_identity.sql` dosyasında. Room 4→5 geçişi Android'e ait.
