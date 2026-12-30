.PHONY: help setup test apk install clean distclean

help:
	@echo "make setup      fetch TinyASR and build it (once, a few minutes)"
	@echo "make test       unit tests, then real clips through the speech models"
	@echo "make apk        build out/dictula.apk"
	@echo "make install    build, then install on the phone or emulator adb sees"
	@echo "make clean      remove the APK and build leftovers"
	@echo "make distclean  remove everything that was built"

setup:
	git submodule update --init
	scripts/build-tinyasr.sh

test:
	scripts/test.sh

apk:
	scripts/build-apk.sh

install: apk
	scripts/install.sh

clean:
	rm -rf out/work out/dictula.apk out/try_file

distclean:
	rm -rf out blood/vendor
