SUMMARY = "OneKVM ZeroTier service extension"
HOMEPAGE = "https://www.zerotier.com/"
LICENSE = "GPL-3.0-only & MPL-2.0"
ONEKVM_ZEROTIER_SOURCE ?= "${UNPACKDIR}/zerotier-one"
ONEKVM_EXTENSION_SOURCE ?= "${S}"
ONEKVM_EXTENSION_SOURCE_REV ?= "${ONEKVM_COMPONENT_SRCREV}"
do_compile[vardeps] += "ONEKVM_EXTENSION_SOURCE_REV"
LIC_FILES_CHKSUM = "\
    file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
    file://${ONEKVM_ZEROTIER_SOURCE}/LICENSE-MPL.txt;md5=9741c346eef56131163e13b9db1241b3 \
"
PR = "r10"

ZEROTIER_VERSION = "1.16.2"
ONEKVM_COMPONENT_GIT_URI ??= "git://github.com/onekvm/onekvm-extension-zerotier.git;protocol=https;branch=main"
ONEKVM_COMPONENT_SRCREV ??= ""
SRC_URI = "\
    ${ONEKVM_COMPONENT_GIT_URI};name=extension;destsuffix=extension \
    git://github.com/zerotier/ZeroTierOne.git;protocol=https;nobranch=1;name=upstream;destsuffix=zerotier-one \
    file://0001-Broker-OneKVM-userdata-writes.patch;patchdir=../zerotier-one \
"
SRCREV_extension = "${ONEKVM_COMPONENT_SRCREV}"
SRCREV_upstream = "fc5c3ec22090b5b2a0f274e863651fe9ca489bf4"
SRCREV_FORMAT = "extension_upstream"
S = "${UNPACKDIR}/extension"

inherit onekvm-extension onekvm-screen-app

DEPENDS += "json-c"

ONEKVM_EXTENSION_ID = "zerotier"
ONEKVM_EXTENSION_API_VERSION = "2"
ONEKVM_EXTENSION_MANIFEST_TEMPLATE = "${ONEKVM_EXTENSION_SOURCE}/manifest.json.in"

PACKAGES = "${PN}-dbg zerotier-one ${PN}"
FILES:${PN} = "\
    ${ONEKVM_EXTENSION_ROOT}/bin/onekvm-zerotier-controller \
    ${ONEKVM_EXTENSION_ROOT}/manifest.json \
    ${ONEKVM_EXTENSION_ROOT}/web \
    ${ONEKVM_EXTENSION_ROOT}/screen-app \
"
FILES:zerotier-one = "\
    ${bindir}/zerotier-one \
    ${bindir}/zerotier-cli \
"
RDEPENDS:${PN} += "zerotier-one onekvm-zerotier-state-write onekvm-kernel-module-tun onekvm-extension-dedicated-account"
RPROVIDES:zerotier-one += "onekvm-zerotier-state-write"
RREPLACES:zerotier-one += "${PN}-runtime (<= 1.0.2-r1)"
RCONFLICTS:zerotier-one += "${PN}-runtime (<= 1.0.2-r1)"
INSANE_SKIP:${PN}-dbg += "buildpaths"

do_configure[noexec] = "1"

do_compile() {
    install -d ${B}/bin
    ${CXX} ${CXXFLAGS} -I${STAGING_INCDIR} \
        ${ONEKVM_EXTENSION_SOURCE}/src/main.cpp ${STAGING_LIBDIR}/libjson-c.a -lm ${LDFLAGS} \
        -o ${B}/bin/onekvm-zerotier-controller

    # Network membership is managed by the controller; desktop OIDC is unused.
    oe_runmake -C ${ONEKVM_ZEROTIER_SOURCE} one ZT_SSO_SUPPORTED=0 \
        CC="${CC}" CXX="${CXX}" AR="${AR}" \
        CFLAGS="${CFLAGS}" CXXFLAGS="${CXXFLAGS} -I${ONEKVM_EXTENSION_SOURCE}/src" LDFLAGS="${LDFLAGS}" \
        DEFS="-DZT_ONE_NO_ROOT_CHECK"
}
do_compile[dirs] = "${B}"

do_install() {
    oe_runmake -C ${ONEKVM_EXTENSION_SOURCE} install \
        CONTROLLER_BINARY=${B}/bin/onekvm-zerotier-controller \
        RUNTIME_BINARY=${ONEKVM_ZEROTIER_SOURCE}/zerotier-one \
        DESTDIR=${D} PREFIX=${ONEKVM_EXTENSION_ROOT} BINDIR=${bindir} \
        VERSION=${PV} ARCH=${TARGET_ARCH}
}
