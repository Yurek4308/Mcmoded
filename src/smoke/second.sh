#!/bin/bash
# Друга гра для перевірок на двох: чекає, доки перша відчинить двері, і заходить до неї.
rm -rf build/duo && mkdir -p build/guest build/duo
printf 'onboardAccessibility:false\nrenderDistance:5\ntutorialStep:none\npauseOnLostFocus:false\nmaxFps:12\nlang:uk_ua\njoinedFirstServer:true\nskipMultiplayerWarning:true\n' > build/guest/options.txt
for i in $(seq 600); do [ -f build/duo/open ] && break; sleep 1; done
export ALSOFT_DRIVERS=null
LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew runGuest > guest.log 2>&1
