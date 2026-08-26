SUMMARY = "SFP PHY I2C Initialization and DHCP setup"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SVC_NAME = "sfp-init"
SVC_TEMPLATE = "${SVC_NAME}@"
SVC_INSTANCE = "${SVC_NAME}@${SFPFIX_I2C_BUS}-${SFPFIX_IFACE}"

SRC_URI = " \
    file://sfp-init.sh \
    file://${SVC_TEMPLATE}.service \
"

S = "${WORKDIR}"

inherit systemd

SYSTEMD_PACKAGES = "${PN}"
SYSTEMD_SERVICE:${PN} = "${SVC_INSTANCE}.service"

FILES:${PN} += "${libdir}/systemd/network/10-${SFPFIX_IFACE}.network"

RDEPENDS:${PN} += "i2c-tools"

do_compile() {
    cat << EOF > ${B}/10-${SFPFIX_IFACE}.network
[Match]
Name=${SFPFIX_IFACE}

[Network]
DHCP=yes
LinkOnline=yes

[DHCPv4]
RouteMetric=100
EOF
}

do_install() {
    # Install initialization script
    install -d ${D}${sbindir}
    install -m 0755 ${S}/sfp-init.sh ${D}${sbindir}/sfp-init.sh

    # Install systemd services
    install -d ${D}${systemd_system_unitdir}
    install -m 0644 ${WORKDIR}/${SVC_TEMPLATE}.service ${D}${systemd_system_unitdir}/${SVC_TEMPLATE}.service

    # Install systemd-networkd DHCP configuration
    install -d ${D}${sysconfdir}/systemd/network
    install -m 0644 ${B}/10-${SFPFIX_IFACE}.network ${D}${sysconfdir}/systemd/network/10-${SFPFIX_IFACE}.network
}

FILES:${PN} += " \
    ${sbindir}/sfp-init.sh \
    ${systemd_system_unitdir}/${SVC_TEMPLATE}.service \
    ${sysconfdir}/systemd/network/10-${SFPFIX_IFACE}.network \
"