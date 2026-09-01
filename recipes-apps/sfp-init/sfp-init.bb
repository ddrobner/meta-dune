SUMMARY = "SFP PHY I2C Initialization and DHCP setup"
DESCRIPTION = "Initializes Marvell 88E1111 PHY chips commonly found in SFP \
modules over I2C, then configures the network interface for DHCP. Installs a \
systemd service or a SysV init script, selected automatically from the \
DISTRO_FEATURES provided by Yocto."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

# Hardware configuration - can be overridden in local.conf
SFPFIX_I2C_BUS ?= "3"
# Interface naming differs between init systems:
#   - systemd uses predictable names (e.g. end1)
#   - sysvinit/busybox uses classic names (e.g. eth1)
SFPFIX_IFACE ?= "${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'end1', 'eth1', d)}"

SVC_NAME = "sfp-init"
SVC_UNIT = "${SVC_NAME}.service"

INITSCRIPT_NAME = "sfp-init"
# Start early in the boot sequence (rcS) so the network interface is ready
# before services that depend on it come up.
INITSCRIPT_PARAMS = "start 20 S . stop 20 0 1 6 ."

SRC_URI = "file://sfp-init.sh"

S = "${WORKDIR}"

inherit update-rc.d systemd

SYSTEMD_PACKAGES = "${PN}"
SYSTEMD_SERVICE:${PN} = "${SVC_UNIT}"

RDEPENDS:${PN} += "i2c-tools"

do_compile() {
    if ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'true', 'false', d)}; then
        # Generate the systemd service unit with the hardware settings baked in
        cat << EOF > ${B}/${SVC_UNIT}
[Unit]
Description=Initialize and Reset SFP SerDes PHY on ${SFPFIX_IFACE}
DefaultDependencies=no
Requires=sys-subsystem-net-devices-${SFPFIX_IFACE}.device
After=sys-subsystem-net-devices-${SFPFIX_IFACE}.device local-fs.target network.target

[Service]
Type=oneshot
ExecStart=${sbindir}/sfp-init.sh ${SFPFIX_I2C_BUS}-${SFPFIX_IFACE}
RemainAfterExit=yes

[Install]
WantedBy=multi-user.target
EOF

        # Generate the systemd-networkd DHCP configuration
        cat << EOF > ${B}/10-${SFPFIX_IFACE}.network
[Match]
Name=${SFPFIX_IFACE}

[Network]
DHCP=yes
LinkOnline=yes

[DHCPv4]
RouteMetric=100
EOF
    fi

    if ${@bb.utils.contains('DISTRO_FEATURES', 'sysvinit', 'true', 'false', d)}; then
        # Generate the SysV init script with the hardware settings baked in
        cat << EOF > ${B}/sfp-init.init
#!/bin/sh
### BEGIN INIT INFO
# Provides:          sfp-init
# Required-Start:    \$local_fs \$network
# Required-Stop:
# Default-Start:     S
# Default-Stop:      0 1 6
# Short-Description: Initialize and Reset SFP SerDes PHY
### END INIT INFO

case "\$1" in
    start)
        echo "Starting SFP initialization on bus ${SFPFIX_I2C_BUS} (${SFPFIX_IFACE})..."
        ${sbindir}/sfp-init.sh "${SFPFIX_I2C_BUS}-${SFPFIX_IFACE}"
        ;;
    stop)
        ;;
    restart|reload)
        "\$0" start
        ;;
    *)
        echo "Usage: \$0 {start|stop|restart}"
        exit 1
        ;;
esac

exit 0
EOF

        # Generate the busybox ifupdown interfaces configuration
        cat << EOF > ${B}/interfaces.${SFPFIX_IFACE}
auto ${SFPFIX_IFACE}
iface ${SFPFIX_IFACE} inet dhcp
    metric 100
EOF
    fi
}

do_install() {
    # Install the core initialization script (shared by both init systems)
    install -d ${D}${sbindir}
    install -m 0755 ${S}/sfp-init.sh ${D}${sbindir}/sfp-init.sh

    if ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'true', 'false', d)}; then
        # Install the systemd service unit
        install -d ${D}${systemd_system_unitdir}
        install -m 0644 ${B}/${SVC_UNIT} ${D}${systemd_system_unitdir}/${SVC_UNIT}

        # Install systemd-networkd DHCP configuration
        install -d ${D}${sysconfdir}/systemd/network
        install -m 0644 ${B}/10-${SFPFIX_IFACE}.network ${D}${sysconfdir}/systemd/network/10-${SFPFIX_IFACE}.network
    fi

    if ${@bb.utils.contains('DISTRO_FEATURES', 'sysvinit', 'true', 'false', d)}; then
        # Install the SysV init script
        install -d ${D}${sysconfdir}/init.d
        install -m 0755 ${B}/sfp-init.init ${D}${sysconfdir}/init.d/${INITSCRIPT_NAME}

        # Install the busybox interfaces configuration
        install -d ${D}${sysconfdir}/network/interfaces.d
        install -m 0644 ${B}/interfaces.${SFPFIX_IFACE} ${D}${sysconfdir}/network/interfaces.d/${SFPFIX_IFACE}
    fi
}

FILES:${PN} += " \
    ${sbindir}/sfp-init.sh \
    ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', '${systemd_system_unitdir}/${SVC_UNIT} ${sysconfdir}/systemd/network/10-${SFPFIX_IFACE}.network', '', d)} \
    ${@bb.utils.contains('DISTRO_FEATURES', 'sysvinit', '${sysconfdir}/init.d/${INITSCRIPT_NAME} ${sysconfdir}/network/interfaces.d/${SFPFIX_IFACE}', '', d)} \
"