#!/bin/bash
# Drives the real APK on an emulator: a call, the charger, the evening, sharing, the widget.
P=bg.anastasov.vazelche; mkdir -p shots; FAIL=0
shot() { sleep "${2:-1}"; adb exec-out screencap -p > /tmp/s.png; convert /tmp/s.png -resize 540x shots/$1.jpg 2>/dev/null || cp /tmp/s.png shots/$1.png; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }
check() { if [ "$2" = 1 ]; then echo "OK   $1"; else echo "FAIL $1"; FAIL=1; fi | tee -a shots/result.txt; }
has() { ui | grep -q "$1" && echo 1 || echo 0; }
card() { adb shell dumpsys window windows | grep -qE "Window #.* u0 $P\}" && echo 1 || echo 0; }
notes() { adb shell dumpsys notification --noredact | grep -q "$1" && echo 1 || echo 0; }
top() { for i in 1 2 3; do adb shell input swipe 500 600 500 2000 150; done; sleep 2; }
left() { adb shell cat /data/data/$P/files/items.json; }
tap() { python3 - "$1" <<'PY'
import re,subprocess,sys
x=subprocess.run('adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml',shell=True,capture_output=True,text=True).stdout
for n in re.findall(r'<node[^>]*>',x):
    if sys.argv[1] in n:
        a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())
        subprocess.run(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)]); print('tap',sys.argv[1]); break
else: print('NOT FOUND',sys.argv[1])
PY
}
adb root; sleep 3; adb wait-for-device; adb logcat -G 8M
adb shell settings put global hide_error_dialogs 1
adb emu power ac off; adb emu power status discharging
adb install Vazelche.apk
adb shell cmd statusbar collapse
adb shell am start -n $P/.MainActivity; shot 01-empty 7

adb shell am force-stop $P
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
for p in READ_PHONE_STATE READ_CALL_LOG READ_CONTACTS BLUETOOTH_CONNECT; do adb shell pm grant $P android.permission.$p; done
cat > /tmp/items.json <<'J'
[{"id":1,"kind":"call","text":"Да го питам за парите","person":"Мартин","phone":""},{"id":9,"kind":"call","text":"Да му върна книгата","person":"Мартин","phone":""},{"id":2,"kind":"car","text":"Да заредя","person":"","phone":""},{"id":3,"kind":"car","text":"Да върна бормашината","person":"","phone":""},{"id":4,"kind":"plug","text":"Да пусна пералнята","person":"","phone":""},{"id":6,"kind":"shop","text":"Крушка E14","person":"","phone":""},{"id":7,"kind":"shop","text":"Батерии и тиксо","person":"","phone":""},{"id":8,"kind":"none","text":"Да запиша час за зъболекар и да питам дали приемат и в събота сутринта","person":"","phone":""}]
J
adb push /tmp/items.json /data/data/$P/files/items.json
adb shell "chown \$(stat -c %u:%g /data/data/$P/files) /data/data/$P/files/items.json; restorecon /data/data/$P/files/items.json"
adb shell "content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:"
RID=$(adb shell "content query --uri content://com.android.contacts/raw_contacts --projection _id" | grep -o '_id=[0-9]*' | tail -1 | cut -d= -f2)
adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RID --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'Мартин Колев'"
adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$RID --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:0888123456 --bind data2:i:2"

adb shell am start -n $P/.MainActivity; shot 02-home 5
check "показва възлите" $(has "Да го питам за парите")
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell input swipe 500 1700 500 500 300; shot 03-home-end 2
adb shell input swipe 500 500 500 2000 200; sleep 1
tap 'Сетих се за нещо'; shot 04-sheet 3
tap 'Когато се обади Мария'; shot 05-sheet-example 4
tap 'text="Запомни"'; shot 06-tied 3
check "записва пример" $(left | grep -q "Мария" && echo 1 || echo 0)
adb shell input swipe 500 600 500 2000 200; sleep 1
tap 'Да заредя'; shot 07-untied 2
tap 'Върни'; sleep 2; check "връща развързан възел" $(left | grep -q "Да заредя" && echo 1 || echo 0)
top; tap 'Настройки'; shot 08-settings 3
adb shell input swipe 500 1900 500 500 300; shot 09-settings2 2
adb shell input swipe 500 1900 500 500 300; shot 10-settings3 2

adb shell input keyevent HOME; sleep 2
# Every call counts: right after a cold start, and then again and again.
N=0; for k in 1 2 3 4 5 6; do
  [ $((k%2)) = 1 ] && { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; adb shell input keyevent HOME; sleep 1; }
  adb emu gsm call 0888123456 >/dev/null; sleep 6; [ "$(card)" = 1 ] && N=$((N+1)) || adb exec-out screencap -p > shots/miss-$k.png
  adb emu gsm cancel 0888123456 >/dev/null; sleep 11
done
check "всяко от 6 обаждания е уловено ($N)" $([ $N = 6 ] && echo 1 || echo 0)
adb emu gsm call 0888123456; shot 11-call 5
check "картичка при обаждане от Мартин" $([ "$(card)$(notes 'Преди да затвориш')" = 11 ] && echo 1 || echo 0)
check "не показва задачата за Мария" $([ "$(notes 'Да я поканя')" = 0 ] && echo 1 || echo 0)
adb shell input tap 514 1148; shot 12-call-done 0.3; sleep 2
check "отметнатото изчезва от списъка" $(left | grep -q "за парите" && echo 0 || echo 1)
adb emu gsm cancel 0888123456; sleep 11
adb emu gsm call 0899000111; sleep 5; check "мълчи при непознат номер" $([ "$(card)" = 0 ] && echo 1 || echo 0)
adb emu gsm cancel 0899000111; sleep 2

adb emu power ac on; adb emu power status charging; shot 13-plug 5
check "картичка на зарядното" $(card)
adb shell input tap 540 1366; sleep 2; check "После затваря картичката" $([ "$(card)" = 0 ] && echo 1 || echo 0)
adb emu power ac off; adb emu power status discharging; adb shell locksettings set-pin 1234; adb shell input keyevent POWER; sleep 62
adb emu power ac on; adb emu power status charging; sleep 3; adb shell input keyevent WAKEUP; shot 13b-locked 2
check "звуково известие при заключен екран" $(adb shell dumpsys notification --noredact | grep -E "NotificationRecord.*$P" | grep -q "channel=moments" && echo 1 || echo 0)
adb shell input keyevent POWER; sleep 2; adb emu gsm call 0899000111; sleep 1; adb emu gsm cancel 0899000111; sleep 2
adb shell input keyevent POWER; sleep 1; adb emu gsm call 0888123456; shot 13c-locked-call 7
adb shell input tap 764 2045; shot 13e-answered 4
check "вдигане при заключен екран" $(adb shell dumpsys telephony.registry | grep -q "mCallState=2" && echo 1 || echo 0)
adb shell input tap 540 2160; sleep 4
check "затваряне с едно докосване" $(adb shell dumpsys telephony.registry | grep -q "mCallState=2" && echo 0 || echo 1)
sleep 8; check "картичката се прибира след разговора" $([ "$(card)" = 0 ] && echo 1 || echo 0)
adb emu gsm cancel 0888123456; sleep 9; adb shell input keyevent WAKEUP
adb shell input tap 540 1366; sleep 1; adb shell locksettings clear --old 1234; adb shell input keyevent 82; adb shell wm dismiss-keyguard; sleep 2; adb shell input keyevent HOME; shot 13d-unlocked 2
adb shell am broadcast -n $P/.moment.EveningReceiver; sleep 3
adb shell cmd statusbar expand-notifications; shot 14-evening 2
check "вечерно известие" $(adb shell dumpsys notification --noredact | grep -q "Остана ли време" && echo 1 || echo 0)
adb shell cmd statusbar collapse; sleep 1
adb shell "am start -a android.intent.action.SEND -t text/plain -n $P/.QuickActivity --es android.intent.extra.TEXT 'когато се кача в колата да взема колета'"; shot 15-share 4
check "разбира изречение без запетая" $(has "Разбрах: Когато се кача в колата")
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1

adb logcat -d -s Vazelche > shots/calls.txt
adb shell am force-stop $P; adb reboot; sleep 20; adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 3; done; sleep 25; adb root; sleep 4; adb wait-for-device
adb shell input keyevent 82; adb shell wm dismiss-keyguard
adb shell am start -n $P/.MainActivity; sleep 5
top; tap 'Настройки'; sleep 2; adb shell input swipe 500 1900 500 300 200; sleep 1; adb shell input swipe 500 1900 500 300 200; sleep 1
tap 'Сложи бутона'; shot 16-widget 4
tap 'Add'; sleep 2; adb shell input keyevent HOME; shot 17-widget-home 4
check "следи и след рестарт" $(adb shell dumpsys activity services $P | grep -q WatchService && echo 1 || echo 0)
adb logcat -d -b crash > shots/crash.txt; adb logcat -d | grep -E "$P|AndroidRuntime|vazelche" | tail -200 > shots/log.txt
check "без сривове" $(grep -q "Process: $P" shots/crash.txt && echo 0 || echo 1)
grep -q FAIL shots/result.txt && exit 1; exit 0
