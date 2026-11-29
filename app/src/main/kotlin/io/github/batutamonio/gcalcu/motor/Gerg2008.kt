package io.github.batutamonio.gcalcu.motor

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/*
 * GERG-2008 (AGA 8, parte 2): factor de compresibilidad Z y densidad de gases puros y mezclas.
 * Traducción a Kotlin de GERG2008.cpp, versión 2.01, del NIST (github.com/usnistgov/AGA8),
 * solo las rutinas de presión, densidad y energía de Gibbs (para avisar de fase líquida).
 *
 * Nota del NIST, que debe acompañar a todas las copias:
 *
 * This software was developed by employees of the National Institute of Standards and Technology
 * (NIST), an agency of the Federal Government and is being made available as a public service.
 * Pursuant to title 17 United States Code Section 105, works of NIST employees are not subject to
 * copyright protection in the United States. This software may be subject to foreign copyright.
 * Permission in the United States and in foreign countries, to the extent that NIST may hold
 * copyright, to use, copy, modify, create derivative works, and distribute this software and its
 * documentation without fee is hereby granted on a non-exclusive basis, provided that this notice
 * and disclaimer of warranty appears in all copies.
 *
 * THE SOFTWARE IS PROVIDED 'AS IS' WITHOUT ANY WARRANTY OF ANY KIND, EITHER EXPRESSED, IMPLIED, OR
 * STATUTORY, INCLUDING, BUT NOT LIMITED TO, ANY WARRANTY THAT THE SOFTWARE WILL CONFORM TO
 * SPECIFICATIONS, ANY IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, AND
 * FREEDOM FROM INFRINGEMENT, AND ANY WARRANTY THAT THE DOCUMENTATION WILL CONFORM TO THE SOFTWARE,
 * OR ANY WARRANTY THAT THE SOFTWARE WILL BE ERROR FREE. IN NO EVENT SHALL NIST BE LIABLE FOR ANY
 * DAMAGES, INCLUDING, BUT NOT LIMITED TO, DIRECT, INDIRECT, SPECIAL OR CONSEQUENTIAL DAMAGES,
 * ARISING OUT OF, RESULTING FROM, OR IN ANY WAY CONNECTED WITH THIS SOFTWARE, WHETHER OR NOT BASED
 * UPON WARRANTY, CONTRACT, TORT, OR OTHERWISE, WHETHER OR NOT INJURY WAS SUSTAINED BY PERSONS OR
 * PROPERTY OR OTHERWISE, AND WHETHER OR NOT LOSS WAS SUSTAINED FROM, OR AROSE OUT OF THE RESULTS
 * OF, OR USE OF, THE SOFTWARE OR SERVICES PROVIDED HEREUNDER.
 *
 * GERG-2008: Kunz, O. y Wagner, W., J. Chem. Eng. Data 57(11):3032-3091, 2012.
 * Rutinas originales de Eric W. Lemmon; traducción a C++ de Ian H. Bell (NIST).
 */
@Suppress("LocalVariableName", "PropertyName", "FunctionName")
object Gerg2008 {
    /** Componentes en el orden de GERG-2008 (índice 1 a 21). */
    const val NC = 21

    /** Resultado: densidad molar (mol/l), Z, masa molar (g/mol) y densidad (kg/m³). */
    data class Estado(val densidadMolar: Double, val z: Double, val masaMolar: Double, val liquidoMasEstable: Boolean = false) {
        val densidad get() = densidadMolar * masaMolar
    }

    class NoConverge : Exception()

    private const val NcGERG = 21
    private const val MaxFlds = 21
    private const val MaxMdl = 10
    private const val MaxTrmM = 12
    private const val MaxTrmP = 24
    private const val epsilon = 1e-15

    private var RGERG = 0.0
    private var Rs = 0.0
    private var Rsr = 0.0
    private var o13 = 0.0
    private var T0 = 0.0
    private var d0 = 0.0
    private fun ia(a: Int, b: Int) = Array(a) { IntArray(b) }
    private fun da(a: Int, b: Int) = Array(a) { DoubleArray(b) }
    private val coik = ia(MaxFlds + 1, MaxTrmP + 1)
    private val doik = ia(MaxFlds + 1, MaxTrmP + 1)
    private val dijk = ia(MaxMdl + 1, MaxTrmM + 1)
    private var Drold = 0.0
    private var Trold = 0.0
    private var Told = 0.0
    private var Trold2 = 0.0
    private val xold = DoubleArray(MaxFlds + 1)
    private val mNumb = ia(MaxFlds + 1, MaxFlds + 1)
    private val kpol = IntArray(MaxFlds + 1)
    private val kexp = IntArray(MaxFlds + 1)
    private val kpolij = IntArray(MaxMdl + 1)
    private val kexpij = IntArray(MaxMdl + 1)
    private val Dc = DoubleArray(MaxFlds + 1)
    private val Tc = DoubleArray(MaxFlds + 1)
    private val MMiGERG = DoubleArray(MaxFlds + 1)
    private val Vc3 = DoubleArray(MaxFlds + 1)
    private val Tc2 = DoubleArray(MaxFlds + 1)
    private val noik = da(MaxFlds + 1, MaxTrmP + 1)
    private val toik = da(MaxFlds + 1, MaxTrmP + 1)
    private val cijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val eijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val gijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val nijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val tijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val bijk = da(MaxMdl + 1, MaxTrmM + 1)
    private val btij = da(MaxFlds + 1, MaxFlds + 1)
    private val bvij = da(MaxFlds + 1, MaxFlds + 1)
    private val gtij = da(MaxFlds + 1, MaxFlds + 1)
    private val gvij = da(MaxFlds + 1, MaxFlds + 1)
    private val fij = da(MaxFlds + 1, MaxFlds + 1)
    private val th0i = da(MaxFlds + 1, 7 + 1)
    private val n0i = da(MaxFlds + 1, 7 + 1)
    private val taup = da(MaxFlds + 1, MaxTrmP + 1)
    private val taupijk = da(MaxFlds + 1, MaxTrmM + 1)
    private var dPdDsave = 0.0

    init {
        setupTodo()
    }

    // ---------- Interfaz de GCalcu ----------

    /**
     * Estado a [t] (K) y [pKPa] (kPa absolutos) para la composición [x] en fracciones molares,
     * con índices 1..21 (x[0] no se usa). Lanza [NoConverge] si el cálculo no converge.
     */
    @Synchronized
    fun estado(t: Double, pKPa: Double, x: DoubleArray): Estado {
        val mm = masaMolar(x)
        // Si la búsqueda del NIST no converge (p. ej. un líquido claro), se prueba la raíz líquida
        val d = try {
            densidad(t, pKPa, x)
        } catch (e: NoConverge) {
            densidadLiquida(t, pKPa, x) ?: throw e
        }
        val z = if (d > epsilon) pKPa / (d * RGERG * t) else 1.0
        // Si además hay una raíz líquida distinta y su energía de Gibbs es menor, la fase estable
        // es la líquida (el gas calculado sería metaestable). Para mezclas es solo una indicación.
        val dl = densidadLiquida(t, pKPa, x)
        val liquido = dl != null && abs(dl - d) / d > 1e-3 && gibbs(t, dl, x) < gibbs(t, d, x)
        return Estado(d, z, mm, liquido)
    }

    @Synchronized
    fun masaMolar(x: DoubleArray): Double {
        var Mm = 0.0
        for (i in 1..NcGERG) Mm += x[i] * MMiGERG[i]
        return Mm
    }

    // ---------- Rutinas del NIST ----------

    /** PressureGERG: devuelve (P en kPa, Z) y deja d(P)/d(D) en dPdDsave. */
    private fun presion(T: Double, D: Double, x: DoubleArray): Pair<Double, Double> {
        val ar = da(4, 4)
        alpharGERG(0, T, D, x, ar)
        val Z = 1 + ar[0][1]
        val P = D * RGERG * T * Z
        dPdDsave = RGERG * T * (1 + 2 * ar[0][1] + ar[0][2])
        return P to Z
    }

    /** DensityGERG con iFlag = 0 (raíz de fase gas, sin comprobaciones de dos fases). */
    private fun densidad(T: Double, P: Double, x: DoubleArray): Double {
        var nFail = 0
        var iFail = 0
        if (P < epsilon) return 0.0
        val tolr = 0.0000001
        val Dcx = pseudoCriticalDensity(x)
        var D = P / RGERG / T
        val plog = ln(P)
        var vlog = -ln(D)
        for (it in 1..50) {
            if (vlog < -7 || vlog > 100 || it == 20 || it == 30 || it == 40 || iFail == 1) {
                iFail = 0
                if (nFail > 2) throw NoConverge()
                nFail++
                when (nFail) {
                    1 -> D = Dcx * 3
                    2 -> D = Dcx * 2.5
                    3 -> D = Dcx * 2
                }
                vlog = -ln(D)
            }
            D = exp(-vlog)
            val (P2, _) = presion(T, D, x)
            if (dPdDsave < epsilon || P2 < epsilon) {
                var vinc = 0.1
                if (D > Dcx) vinc = -0.1
                if (it > 5) vinc /= 2
                if (it > 10 && it < 20) vinc /= 5
                vlog += vinc
            } else {
                val dpdlv = -D * dPdDsave
                val vdiff = (ln(P2) - plog) * P2 / dpdlv
                vlog += -vdiff
                if (abs(vdiff) < tolr) {
                    if (dPdDsave < 0) {
                        iFail = 1
                    } else {
                        return exp(-vlog)
                    }
                }
            }
        }
        throw NoConverge()
    }

    /** Raíz de fase líquida (Newton desde 3 veces la densidad pseudocrítica), o null si no la hay. */
    private fun densidadLiquida(T: Double, P: Double, x: DoubleArray): Double? {
        if (P < epsilon) return null
        // Newton sobre P (no sobre log P, que oscila en el líquido), con pasos de como mucho el 5 %;
        // si cae en zona inestable (P o dP/dD negativas), avanza hacia densidades mayores
        var D = pseudoCriticalDensity(x) * 3
        for (it in 1..200) {
            if (D <= epsilon || D.isNaN()) return null
            val (P2, _) = presion(T, D, x)
            if (dPdDsave < epsilon) {
                D *= 1.02
                continue
            }
            val paso = ((P2 - P) / dPdDsave).coerceIn(-0.05 * D, 0.05 * D)
            D -= paso
            if (abs(paso) < 1e-9 * D) return D
        }
        return null
    }

    /** Energía de Gibbs adimensional G/RT = 1 + ar01 + a0 + ar00. */
    private fun gibbs(T: Double, D: Double, x: DoubleArray): Double {
        val ar = da(4, 4)
        alpharGERG(1, T, D, x, ar)
        return 1 + ar[0][1] + alpha0GERG(T, D, x) + ar[0][0]
    }

    /** Alpha0GERG: solo a0(0), la energía de Helmholtz del gas ideal / RT. */
    private fun alpha0GERG(T: Double, D: Double, x: DoubleArray): Double {
        var a0 = 0.0
        val LogD = if (D > epsilon) ln(D) else ln(epsilon)
        val LogT = ln(T)
        for (i in 1..NcGERG) {
            if (x[i] > epsilon) {
                val LogxD = LogD + ln(x[i])
                var SumHyp0 = 0.0
                for (j in 4..7) {
                    if (th0i[i][j] > epsilon) {
                        val th0T = th0i[i][j] / T
                        val ep = exp(th0T)
                        val em = 1 / ep
                        val hsn = (ep - em) / 2
                        val hcn = (ep + em) / 2
                        if (j == 4 || j == 6) SumHyp0 += n0i[i][j] * ln(abs(hsn)) else SumHyp0 -= n0i[i][j] * ln(abs(hcn))
                    }
                }
                a0 += x[i] * (LogxD + n0i[i][1] + n0i[i][2] / T - n0i[i][3] * LogT + SumHyp0)
            }
        }
        return a0
    }

    private var TrRed = 0.0
    private var DrRed = 0.0

    private fun reducingParametersGERG(x: DoubleArray) {
        var icheck = 0
        for (i in 1..NcGERG) {
            if (abs(x[i] - xold[i]) > 0.0000001) icheck = 1
            xold[i] = x[i]
        }
        if (icheck == 0) {
            DrRed = Drold
            TrRed = Trold
            return
        }
        Told = 0.0
        Trold2 = 0.0
        var Dr = 0.0
        var Vr = 0.0
        var Tr = 0.0
        for (i in 1..NcGERG) {
            if (x[i] > epsilon) {
                var F = 1.0
                for (j in i..NcGERG) {
                    if (x[j] > epsilon) {
                        val xij = F * (x[i] * x[j]) * (x[i] + x[j])
                        Vr += xij * gvij[i][j] / (bvij[i][j] * x[i] + x[j])
                        Tr += xij * gtij[i][j] / (btij[i][j] * x[i] + x[j])
                        F = 2.0
                    }
                }
            }
        }
        if (Vr > epsilon) Dr = 1 / Vr
        Drold = Dr
        Trold = Tr
        DrRed = Dr
        TrRed = Tr
    }

    /** AlpharGERG: ar[0][1] y ar[0][2]; con itau > 0, también ar[0][0]. */
    private fun alpharGERG(itau: Int, T: Double, D: Double, x: DoubleArray, ar: Array<DoubleArray>) {
        val delp = DoubleArray(7 + 1)
        val Expd = DoubleArray(7 + 1)
        for (i in 0..3) for (j in 0..3) ar[i][j] = 0.0
        reducingParametersGERG(x)
        val Tr = TrRed
        val Dr = DrRed
        val del = D / Dr
        val tau = Tr / T
        val lntau = ln(tau)
        delp[1] = del
        Expd[1] = exp(-delp[1])
        for (i in 2..7) {
            delp[i] = delp[i - 1] * del
            Expd[i] = exp(-delp[i])
        }
        if (abs(T - Told) > 0.0000001 || abs(Tr - Trold2) > 0.0000001) tTermsGERG(lntau, x)
        Told = T
        Trold2 = Tr

        for (i in 1..NcGERG) {
            if (x[i] > epsilon) {
                for (k in 1..kpol[i]) {
                    val ndt = x[i] * delp[doik[i][k]] * taup[i][k]
                    val ndtd = ndt * doik[i][k]
                    ar[0][1] += ndtd
                    ar[0][2] += ndtd * (doik[i][k] - 1)
                    if (itau > 0) ar[0][0] += ndt
                }
                for (k in 1 + kpol[i]..kpol[i] + kexp[i]) {
                    val ndt = x[i] * delp[doik[i][k]] * taup[i][k] * Expd[coik[i][k]]
                    val ex = coik[i][k] * delp[coik[i][k]]
                    val ex2 = doik[i][k] - ex
                    val ex3 = ex2 * (ex2 - 1)
                    ar[0][1] += ndt * ex2
                    ar[0][2] += ndt * (ex3 - coik[i][k] * ex)
                    if (itau > 0) ar[0][0] += ndt
                }
            }
        }
        for (i in 1..NcGERG - 1) {
            if (x[i] > epsilon) {
                for (j in i + 1..NcGERG) {
                    if (x[j] > epsilon) {
                        val mn = mNumb[i][j]
                        if (mn >= 0) {
                            val xijf = x[i] * x[j] * fij[i][j]
                            for (k in 1..kpolij[mn]) {
                                val ndt = xijf * delp[dijk[mn][k]] * taupijk[mn][k]
                                val ndtd = ndt * dijk[mn][k]
                                ar[0][1] += ndtd
                                ar[0][2] += ndtd * (dijk[mn][k] - 1)
                                if (itau > 0) ar[0][0] += ndt
                            }
                            for (k in 1 + kpolij[mn]..kpolij[mn] + kexpij[mn]) {
                                val cij0 = cijk[mn][k] * delp[2]
                                val eij0 = eijk[mn][k] * del
                                val ndt = xijf * nijk[mn][k] * delp[dijk[mn][k]] * exp(cij0 + eij0 + gijk[mn][k] + tijk[mn][k] * lntau)
                                val ex = dijk[mn][k] + 2 * cij0 + eij0
                                val ex2 = (ex * ex - dijk[mn][k] + 2 * cij0)
                                ar[0][1] += ndt * ex
                                ar[0][2] += ndt * ex2
                                if (itau > 0) ar[0][0] += ndt
                            }
                        }
                    }
                }
            }
        }
    }

    private fun tTermsGERG(lntau: Double, x: DoubleArray) {
        val taup0 = DoubleArray(12 + 1)
        val p = 5 // propano: exponentes de la forma corta
        for (k in 1..kpol[p] + kexp[p]) taup0[k] = exp(toik[p][k] * lntau)
        for (i in 1..NcGERG) {
            if (x[i] > epsilon) {
                if (i > 4 && i != 15 && i != 18 && i != 20) {
                    for (k in 1..kpol[i] + kexp[i]) taup[i][k] = noik[i][k] * taup0[k]
                } else {
                    for (k in 1..kpol[i] + kexp[i]) taup[i][k] = noik[i][k] * exp(toik[i][k] * lntau)
                }
            }
        }
        for (i in 1..NcGERG - 1) {
            if (x[i] > epsilon) {
                for (j in i + 1..NcGERG) {
                    if (x[j] > epsilon) {
                        val mn = mNumb[i][j]
                        if (mn >= 0) {
                            for (k in 1..kpolij[mn]) taupijk[mn][k] = nijk[mn][k] * exp(tijk[mn][k] * lntau)
                        }
                    }
                }
            }
        }
    }

    private fun pseudoCriticalDensity(x: DoubleArray): Double {
        var Vcx = 0.0
        for (i in 1..NcGERG) Vcx += x[i] / Dc[i]
        return if (Vcx > epsilon) 1 / Vcx else 0.0
    }

    // ---- Constantes de SetupGERG (traducidas automáticamente del código del NIST) ----
    private fun setup0() {
        RGERG = 8.314472
        Rs = 8.31451
        Rsr = Rs / RGERG
        o13 = 1.0 / 3.0
        for (i in 1..MaxFlds) {
        xold[i] = 0.0
        }
        Told = 0.0
        MMiGERG[1] = 16.04246
        MMiGERG[2] = 28.0134
        MMiGERG[3] = 44.0095
        MMiGERG[4] = 30.06904
        MMiGERG[5] = 44.09562
        MMiGERG[6] = 58.1222
        MMiGERG[7] = 58.1222
        MMiGERG[8] = 72.14878
        MMiGERG[9] = 72.14878
        MMiGERG[10] = 86.17536
        MMiGERG[11] = 100.20194
        MMiGERG[12] = 114.22852
        MMiGERG[13] = 128.2551
        MMiGERG[14] = 142.28168
        MMiGERG[15] = 2.01588
        MMiGERG[16] = 31.9988
        MMiGERG[17] = 28.0101
        MMiGERG[18] = 18.01528
        MMiGERG[19] = 34.08088
        MMiGERG[20] = 4.002602
        MMiGERG[21] = 39.948
        for (i in 1..MaxFlds) {
        kpol[i] = 6
        kexp[i] = 6
        }
        kexp[1] = 18
        kexp[2] = 18
        kexp[4] = 18
        kpol[3] = 4
        kexp[3] = 18
        kpol[15] = 5
        kexp[15] = 9
        kpol[18] = 7
        kexp[18] = 9
        kpol[20] = 4
        kexp[20] = 8
        kpolij[1] = 2
        kexpij[1] = 10
        kpolij[2] = 5
        kexpij[2] = 4
        kpolij[3] = 2
        kexpij[3] = 7
        kpolij[4] = 3
        kexpij[4] = 3
        kpolij[5] = 2
        kexpij[5] = 4
        kpolij[6] = 3
        kexpij[6] = 3
        kpolij[7] = 4
        kexpij[7] = 0
        kpolij[10] = 10
        kexpij[10] = 0
        Dc[1] = 10.139342719
        Dc[2] = 11.1839
        Dc[3] = 10.624978698
        Dc[4] = 6.87085454
        Dc[5] = 5.000043088
        Dc[6] = 3.86014294
        Dc[7] = 3.920016792
        Dc[8] = 3.271
        Dc[9] = 3.215577588
        Dc[10] = 2.705877875
        Dc[11] = 2.315324434
        Dc[12] = 2.056404127
        Dc[13] = 1.81
        Dc[14] = 1.64
        Dc[15] = 14.94
        Dc[16] = 13.63
        Dc[17] = 10.85
        Dc[18] = 17.87371609
        Dc[19] = 10.19
        Dc[20] = 17.399
        Dc[21] = 13.407429659
        Tc[1] = 190.564
        Tc[2] = 126.192
        Tc[3] = 304.1282
        Tc[4] = 305.322
        Tc[5] = 369.825
        Tc[6] = 407.817
        Tc[7] = 425.125
        Tc[8] = 460.35
        Tc[9] = 469.7
        Tc[10] = 507.82
        Tc[11] = 540.13
        Tc[12] = 569.32
        Tc[13] = 594.55
        Tc[14] = 617.7
        Tc[15] = 33.19
        Tc[16] = 154.595
        Tc[17] = 132.86
        Tc[18] = 647.096
        Tc[19] = 373.1
        Tc[20] = 5.1953
        Tc[21] = 150.687
        for (i in 1..MaxFlds) {
        Vc3[i] = 1 / Math.pow(Dc[i], o13) / 2
        Tc2[i] = Math.sqrt(Tc[i])
        coik[i][1] = 0
        doik[i][1] = 1
        toik[i][1] = 0.25
        coik[i][2] = 0
        doik[i][2] = 1
        toik[i][2] = 1.125
        coik[i][3] = 0
        doik[i][3] = 1
        toik[i][3] = 1.5
        coik[i][4] = 0
        doik[i][4] = 2
        toik[i][4] = 1.375
        coik[i][5] = 0
        doik[i][5] = 3
        toik[i][5] = 0.25
        coik[i][6] = 0
        doik[i][6] = 7
        toik[i][6] = 0.875
        coik[i][7] = 1
        doik[i][7] = 2
        toik[i][7] = 0.625
        coik[i][8] = 1
        doik[i][8] = 5
        toik[i][8] = 1.75
        coik[i][9] = 2
        doik[i][9] = 1
        toik[i][9] = 3.625
        coik[i][10] = 2
        doik[i][10] = 4
        toik[i][10] = 3.625
        coik[i][11] = 3
        doik[i][11] = 3
        toik[i][11] = 14.5
        coik[i][12] = 3
        doik[i][12] = 4
        toik[i][12] = 12.0
        }
        for (i in 1..4) {
        if (i != 3){
        coik[i][1] = 0
        doik[i][1] = 1
        toik[i][1] = 0.125
        coik[i][2] = 0
        doik[i][2] = 1
        toik[i][2] = 1.125
        coik[i][3] = 0
        doik[i][3] = 2
        toik[i][3] = 0.375
        coik[i][4] = 0
        doik[i][4] = 2
        toik[i][4] = 1.125
        coik[i][5] = 0
        doik[i][5] = 4
        toik[i][5] = 0.625
        coik[i][6] = 0
        doik[i][6] = 4
        toik[i][6] = 1.5
        coik[i][7] = 1
        doik[i][7] = 1
        toik[i][7] = 0.625
        coik[i][8] = 1
        doik[i][8] = 1
        toik[i][8] = 2.625
        coik[i][9] = 1
        doik[i][9] = 1
        toik[i][9] = 2.75
        coik[i][10] = 1
        doik[i][10] = 2
        toik[i][10] = 2.125
        coik[i][11] = 1
        doik[i][11] = 3
        toik[i][11] = 2.0
        coik[i][12] = 1
        doik[i][12] = 6
        toik[i][12] = 1.75
        coik[i][13] = 2
        doik[i][13] = 2
        toik[i][13] = 4.5
        coik[i][14] = 2
        doik[i][14] = 3
        toik[i][14] = 4.75
        coik[i][15] = 2
        doik[i][15] = 3
        toik[i][15] = 5.0
        coik[i][16] = 2
        doik[i][16] = 4
        toik[i][16] = 4.0
        coik[i][17] = 2
        doik[i][17] = 4
        toik[i][17] = 4.5
        coik[i][18] = 3
        doik[i][18] = 2
        toik[i][18] = 7.5
        coik[i][19] = 3
        doik[i][19] = 3
        toik[i][19] = 14.0
        coik[i][20] = 3
        doik[i][20] = 4
        toik[i][20] = 11.5
        coik[i][21] = 6
        doik[i][21] = 5
        toik[i][21] = 26.0
        coik[i][22] = 6
        doik[i][22] = 6
        toik[i][22] = 28.0
        coik[i][23] = 6
        doik[i][23] = 6
        toik[i][23] = 30.0
        coik[i][24] = 6
        doik[i][24] = 7
        toik[i][24] = 16.0
        }
        }
    }

    private fun setup1() {
        noik[1][1] = 0.57335704239162
        noik[1][2] = -1.676068752373
        noik[1][3] = 0.23405291834916
        noik[1][4] = -0.21947376343441
        noik[1][5] = 0.016369201404128
        noik[1][6] = 0.01500440638928
        noik[1][7] = 0.098990489492918
        noik[1][8] = 0.58382770929055
        noik[1][9] = -0.7478686756039
        noik[1][10] = 0.30033302857974
        noik[1][11] = 0.20985543806568
        noik[1][12] = -0.018590151133061
        noik[1][13] = -0.15782558339049
        noik[1][14] = 0.12716735220791
        noik[1][15] = -0.032019743894346
        noik[1][16] = -0.068049729364536
        noik[1][17] = 0.024291412853736
        noik[1][18] = 5.1440451639444E-03
        noik[1][19] = -0.019084949733532
        noik[1][20] = 5.5229677241291E-03
        noik[1][21] = -4.4197392976085E-03
        noik[1][22] = 0.040061416708429
        noik[1][23] = -0.033752085907575
        noik[1][24] = -2.5127658213357E-03
        noik[2][1] = 0.59889711801201
        noik[2][2] = -1.6941557480731
        noik[2][3] = 0.24579736191718
        noik[2][4] = -0.23722456755175
        noik[2][5] = 0.017954918715141
        noik[2][6] = 0.014592875720215
        noik[2][7] = 0.10008065936206
        noik[2][8] = 0.73157115385532
        noik[2][9] = -0.88372272336366
        noik[2][10] = 0.31887660246708
        noik[2][11] = 0.20766491728799
        noik[2][12] = -0.019379315454158
        noik[2][13] = -0.16936641554983
        noik[2][14] = 0.13546846041701
        noik[2][15] = -0.033066712095307
        noik[2][16] = -0.060690817018557
        noik[2][17] = 0.012797548292871
        noik[2][18] = 5.8743664107299E-03
        noik[2][19] = -0.018451951971969
        noik[2][20] = 4.7226622042472E-03
        noik[2][21] = -5.2024079680599E-03
        noik[2][22] = 0.043563505956635
        noik[2][23] = -0.036251690750939
        noik[2][24] = -2.8974026866543E-03
        noik[4][1] = 0.63596780450714
        noik[4][2] = -1.7377981785459
        noik[4][3] = 0.28914060926272
        noik[4][4] = -0.33714276845694
        noik[4][5] = 0.022405964699561
        noik[4][6] = 0.015715424886913
        noik[4][7] = 0.11450634253745
        noik[4][8] = 1.0612049379745
        noik[4][9] = -1.2855224439423
        noik[4][10] = 0.39414630777652
        noik[4][11] = 0.31390924682041
        noik[4][12] = -0.021592277117247
        noik[4][13] = -0.21723666564905
        noik[4][14] = -0.28999574439489
        noik[4][15] = 0.42321173025732
        noik[4][16] = 0.04643410025926
        noik[4][17] = -0.13138398329741
        noik[4][18] = 0.011492850364368
        noik[4][19] = -0.033387688429909
        noik[4][20] = 0.015183171583644
        noik[4][21] = -4.7610805647657E-03
        noik[4][22] = 0.046917166277885
        noik[4][23] = -0.039401755804649
        noik[4][24] = -3.2569956247611E-03
        noik[5][1] = 1.0403973107358
        noik[5][2] = -2.8318404081403
        noik[5][3] = 0.84393809606294
        noik[5][4] = -0.076559591850023
        noik[5][5] = 0.09469737305728
        noik[5][6] = 2.4796475497006E-04
        noik[5][7] = 0.2774376042287
        noik[5][8] = -0.043846000648377
        noik[5][9] = -0.2699106478435
        noik[5][10] = -0.06931341308986
        noik[5][11] = -0.029632145981653
        noik[5][12] = 0.01404012675138
        noik[6][1] = 1.04293315891
        noik[6][2] = -2.8184272548892
        noik[6][3] = 0.8617623239785
        noik[6][4] = -0.10613619452487
        noik[6][5] = 0.098615749302134
        noik[6][6] = 2.3948208682322E-04
        noik[6][7] = 0.3033000485695
        noik[6][8] = -0.041598156135099
        noik[6][9] = -0.29991937470058
        noik[6][10] = -0.080369342764109
        noik[6][11] = -0.029761373251151
        noik[6][12] = 0.01305963030314
        noik[7][1] = 1.0626277411455
        noik[7][2] = -2.862095182835
        noik[7][3] = 0.88738233403777
        noik[7][4] = -0.12570581155345
        noik[7][5] = 0.10286308708106
        noik[7][6] = 2.5358040602654E-04
        noik[7][7] = 0.32325200233982
        noik[7][8] = -0.037950761057432
        noik[7][9] = -0.32534802014452
        noik[7][10] = -0.079050969051011
        noik[7][11] = -0.020636720547775
        noik[7][12] = 0.005705380933475
        noik[8][1] = 1.0963
        noik[8][2] = -3.0402
        noik[8][3] = 1.0317
        noik[8][4] = -0.1541
        noik[8][5] = 0.11535
        noik[8][6] = 0.00029809
        noik[8][7] = 0.39571
        noik[8][8] = -0.045881
        noik[8][9] = -0.35804
        noik[8][10] = -0.10107
        noik[8][11] = -0.035484
        noik[8][12] = 0.018156
        noik[9][1] = 1.0968643098001
        noik[9][2] = -2.9988888298061
        noik[9][3] = 0.99516886799212
        noik[9][4] = -0.16170708558539
        noik[9][5] = 0.11334460072775
        noik[9][6] = 2.6760595150748E-04
        noik[9][7] = 0.40979881986931
        noik[9][8] = -0.040876423083075
        noik[9][9] = -0.38169482469447
        noik[9][10] = -0.10931956843993
        noik[9][11] = -0.03207322332799
        noik[9][12] = 0.016877016216975
        noik[10][1] = 1.0553238013661
        noik[10][2] = -2.6120615890629
        noik[10][3] = 0.7661388296726
        noik[10][4] = -0.29770320622459
        noik[10][5] = 0.11879907733358
        noik[10][6] = 2.7922861062617E-04
        noik[10][7] = 0.46347589844105
        noik[10][8] = 0.011433196980297
        noik[10][9] = -0.48256968738131
        noik[10][10] = -0.093750558924659
        noik[10][11] = -6.7273247155994E-03
        noik[10][12] = -5.1141583585428E-03
        noik[11][1] = 1.0543747645262
        noik[11][2] = -2.6500681506144
        noik[11][3] = 0.81730047827543
        noik[11][4] = -0.30451391253428
        noik[11][5] = 0.122538687108
        noik[11][6] = 2.7266472743928E-04
    }

    private fun setup2() {
        noik[11][7] = 0.4986582568167
        noik[11][8] = -7.1432815084176E-04
        noik[11][9] = -0.5423689552545
        noik[11][10] = -0.13801821610756
        noik[11][11] = -6.1595287380011E-03
        noik[11][12] = 4.8602510393022E-04
        noik[12][1] = 1.0722544875633
        noik[12][2] = -2.4632951172003
        noik[12][3] = 0.65386674054928
        noik[12][4] = -0.36324974085628
        noik[12][5] = 0.12713269626764
        noik[12][6] = 3.071357277793E-04
        noik[12][7] = 0.5265685698754
        noik[12][8] = 0.019362862857653
        noik[12][9] = -0.58939426849155
        noik[12][10] = -0.14069963991934
        noik[12][11] = -7.8966330500036E-03
        noik[12][12] = 3.3036597968109E-03
        noik[13][1] = 1.1151
        noik[13][2] = -2.702
        noik[13][3] = 0.83416
        noik[13][4] = -0.38828
        noik[13][5] = 0.1376
        noik[13][6] = 0.00028185
        noik[13][7] = 0.62037
        noik[13][8] = 0.015847
        noik[13][9] = -0.61726
        noik[13][10] = -0.15043
        noik[13][11] = -0.012982
        noik[13][12] = 0.0044325
        noik[14][1] = 1.0461
        noik[14][2] = -2.4807
        noik[14][3] = 0.74372
        noik[14][4] = -0.52579
        noik[14][5] = 0.15315
        noik[14][6] = 0.00032865
        noik[14][7] = 0.84178
        noik[14][8] = 0.055424
        noik[14][9] = -0.73555
        noik[14][10] = -0.18507
        noik[14][11] = -0.020775
        noik[14][12] = 0.012335
        noik[16][1] = 0.88878286369701
        noik[16][2] = -2.4879433312148
        noik[16][3] = 0.59750190775886
        noik[16][4] = 9.6501817061881E-03
        noik[16][5] = 0.07197042871277
        noik[16][6] = 2.2337443000195E-04
        noik[16][7] = 0.18558686391474
        noik[16][8] = -0.03812936803576
        noik[16][9] = -0.15352245383006
        noik[16][10] = -0.026726814910919
        noik[16][11] = -0.025675298677127
        noik[16][12] = 9.5714302123668E-03
        noik[17][1] = 0.90554
        noik[17][2] = -2.4515
        noik[17][3] = 0.53149
        noik[17][4] = 0.024173
        noik[17][5] = 0.072156
        noik[17][6] = 0.00018818
        noik[17][7] = 0.19405
        noik[17][8] = -0.043268
        noik[17][9] = -0.12778
        noik[17][10] = -0.027896
        noik[17][11] = -0.034154
        noik[17][12] = 0.016329
        noik[19][1] = 0.87641
        noik[19][2] = -2.0367
        noik[19][3] = 0.21634
        noik[19][4] = -0.050199
        noik[19][5] = 0.066994
        noik[19][6] = 0.00019076
        noik[19][7] = 0.20227
        noik[19][8] = -0.0045348
        noik[19][9] = -0.2223
        noik[19][10] = -0.034714
        noik[19][11] = -0.014885
        noik[19][12] = 0.0074154
        noik[21][1] = 0.85095714803969
        noik[21][2] = -2.400322294348
        noik[21][3] = 0.54127841476466
        noik[21][4] = 0.016919770692538
        noik[21][5] = 0.068825965019035
        noik[21][6] = 2.1428032815338E-04
        noik[21][7] = 0.17429895321992
        noik[21][8] = -0.033654495604194
        noik[21][9] = -0.13526799857691
        noik[21][10] = -0.016387350791552
        noik[21][11] = -0.024987666851475
        noik[21][12] = 8.8769204815709E-03
        coik[3][1] = 0
        doik[3][1] = 1
        toik[3][1] = 0.0
        noik[3][1] = 0.52646564804653
        coik[3][2] = 0
        doik[3][2] = 1
        toik[3][2] = 1.25
        noik[3][2] = -1.4995725042592
        coik[3][3] = 0
        doik[3][3] = 2
        toik[3][3] = 1.625
        noik[3][3] = 0.27329786733782
        coik[3][4] = 0
        doik[3][4] = 3
        toik[3][4] = 0.375
        noik[3][4] = 0.12949500022786
        coik[3][5] = 1
        doik[3][5] = 3
        toik[3][5] = 0.375
        noik[3][5] = 0.15404088341841
        coik[3][6] = 1
        doik[3][6] = 3
        toik[3][6] = 1.375
        noik[3][6] = -0.58186950946814
        coik[3][7] = 1
        doik[3][7] = 4
        toik[3][7] = 1.125
        noik[3][7] = -0.18022494838296
        coik[3][8] = 1
        doik[3][8] = 5
        toik[3][8] = 1.375
        noik[3][8] = -0.095389904072812
        coik[3][9] = 1
        doik[3][9] = 6
        toik[3][9] = 0.125
        noik[3][9] = -8.0486819317679E-03
        coik[3][10] = 1
        doik[3][10] = 6
        toik[3][10] = 1.625
        noik[3][10] = -0.03554775127309
        coik[3][11] = 2
        doik[3][11] = 1
        toik[3][11] = 3.75
        noik[3][11] = -0.28079014882405
        coik[3][12] = 2
        doik[3][12] = 4
        toik[3][12] = 3.5
        noik[3][12] = -0.082435890081677
        coik[3][13] = 3
        doik[3][13] = 1
        toik[3][13] = 7.5
        noik[3][13] = 0.010832427979006
        coik[3][14] = 3
        doik[3][14] = 1
        toik[3][14] = 8.0
        noik[3][14] = -6.7073993161097E-03
        coik[3][15] = 3
        doik[3][15] = 3
        toik[3][15] = 6.0
        noik[3][15] = -4.6827907600524E-03
    }

    private fun setup3() {
        coik[3][16] = 3
        doik[3][16] = 3
        toik[3][16] = 16.0
        noik[3][16] = -0.028359911832177
        coik[3][17] = 3
        doik[3][17] = 4
        toik[3][17] = 11.0
        noik[3][17] = 0.019500174744098
        coik[3][18] = 5
        doik[3][18] = 5
        toik[3][18] = 24.0
        noik[3][18] = -0.21609137507166
        coik[3][19] = 5
        doik[3][19] = 5
        toik[3][19] = 26.0
        noik[3][19] = 0.43772794926972
        coik[3][20] = 5
        doik[3][20] = 5
        toik[3][20] = 28.0
        noik[3][20] = -0.22130790113593
        coik[3][21] = 6
        doik[3][21] = 5
        toik[3][21] = 24.0
        noik[3][21] = 0.015190189957331
        coik[3][22] = 6
        doik[3][22] = 5
        toik[3][22] = 26.0
        noik[3][22] = -0.0153809489533
        coik[15][1] = 0
        doik[15][1] = 1
        toik[15][1] = 0.5
        noik[15][1] = 5.3579928451252
        coik[15][2] = 0
        doik[15][2] = 1
        toik[15][2] = 0.625
        noik[15][2] = -6.2050252530595
        coik[15][3] = 0
        doik[15][3] = 2
        toik[15][3] = 0.375
        noik[15][3] = 0.13830241327086
        coik[15][4] = 0
        doik[15][4] = 2
        toik[15][4] = 0.625
        noik[15][4] = -0.071397954896129
        coik[15][5] = 0
        doik[15][5] = 4
        toik[15][5] = 1.125
        noik[15][5] = 0.015474053959733
        coik[15][6] = 1
        doik[15][6] = 1
        toik[15][6] = 2.625
        noik[15][6] = -0.14976806405771
        coik[15][7] = 1
        doik[15][7] = 5
        toik[15][7] = 0.0
        noik[15][7] = -0.026368723988451
        coik[15][8] = 1
        doik[15][8] = 5
        toik[15][8] = 0.25
        noik[15][8] = 0.056681303156066
        coik[15][9] = 1
        doik[15][9] = 5
        toik[15][9] = 1.375
        noik[15][9] = -0.060063958030436
        coik[15][10] = 2
        doik[15][10] = 1
        toik[15][10] = 4.0
        noik[15][10] = -0.45043942027132
        coik[15][11] = 2
        doik[15][11] = 1
        toik[15][11] = 4.25
        noik[15][11] = 0.424788402445
        coik[15][12] = 3
        doik[15][12] = 2
        toik[15][12] = 5.0
        noik[15][12] = -0.021997640827139
        coik[15][13] = 3
        doik[15][13] = 5
        toik[15][13] = 8.0
        noik[15][13] = -0.01049952137453
        coik[15][14] = 5
        doik[15][14] = 1
        toik[15][14] = 8.0
        noik[15][14] = -2.8955902866816E-03
        coik[18][1] = 0
        doik[18][1] = 1
        toik[18][1] = 0.5
        noik[18][1] = 0.82728408749586
        coik[18][2] = 0
        doik[18][2] = 1
        toik[18][2] = 1.25
        noik[18][2] = -1.8602220416584
        coik[18][3] = 0
        doik[18][3] = 1
        toik[18][3] = 1.875
        noik[18][3] = -1.1199009613744
        coik[18][4] = 0
        doik[18][4] = 2
        toik[18][4] = 0.125
        noik[18][4] = 0.15635753976056
        coik[18][5] = 0
        doik[18][5] = 2
        toik[18][5] = 1.5
        noik[18][5] = 0.87375844859025
        coik[18][6] = 0
        doik[18][6] = 3
        toik[18][6] = 1.0
        noik[18][6] = -0.36674403715731
        coik[18][7] = 0
        doik[18][7] = 4
        toik[18][7] = 0.75
        noik[18][7] = 0.053987893432436
        coik[18][8] = 1
        doik[18][8] = 1
        toik[18][8] = 1.5
        noik[18][8] = 1.0957690214499
        coik[18][9] = 1
        doik[18][9] = 5
        toik[18][9] = 0.625
        noik[18][9] = 0.053213037828563
        coik[18][10] = 1
        doik[18][10] = 5
        toik[18][10] = 2.625
        noik[18][10] = 0.013050533930825
        coik[18][11] = 2
        doik[18][11] = 1
        toik[18][11] = 5.0
        noik[18][11] = -0.41079520434476
        coik[18][12] = 2
        doik[18][12] = 2
        toik[18][12] = 4.0
        noik[18][12] = 0.1463744334412
        coik[18][13] = 2
        doik[18][13] = 4
        toik[18][13] = 4.5
        noik[18][13] = -0.055726838623719
        coik[18][14] = 3
        doik[18][14] = 4
        toik[18][14] = 3.0
        noik[18][14] = -0.0112017741438
        coik[18][15] = 5
        doik[18][15] = 1
        toik[18][15] = 4.0
        noik[18][15] = -6.6062758068099E-03
        coik[18][16] = 5
        doik[18][16] = 1
        toik[18][16] = 6.0
        noik[18][16] = 4.6918522004538E-03
        coik[20][1] = 0
        doik[20][1] = 1
    }

    private fun setup4() {
        toik[20][1] = 0.0
        noik[20][1] = -0.45579024006737
        coik[20][2] = 0
        doik[20][2] = 1
        toik[20][2] = 0.125
        noik[20][2] = 1.2516390754925
        coik[20][3] = 0
        doik[20][3] = 1
        toik[20][3] = 0.75
        noik[20][3] = -1.5438231650621
        coik[20][4] = 0
        doik[20][4] = 4
        toik[20][4] = 1.0
        noik[20][4] = 0.020467489707221
        coik[20][5] = 1
        doik[20][5] = 1
        toik[20][5] = 0.75
        noik[20][5] = -0.34476212380781
        coik[20][6] = 1
        doik[20][6] = 3
        toik[20][6] = 2.625
        noik[20][6] = -0.020858459512787
        coik[20][7] = 1
        doik[20][7] = 5
        toik[20][7] = 0.125
        noik[20][7] = 0.016227414711778
        coik[20][8] = 1
        doik[20][8] = 5
        toik[20][8] = 1.25
        noik[20][8] = -0.057471818200892
        coik[20][9] = 1
        doik[20][9] = 5
        toik[20][9] = 2.0
        noik[20][9] = 0.019462416430715
        coik[20][10] = 2
        doik[20][10] = 2
        toik[20][10] = 1.0
        noik[20][10] = -0.03329568012302
        coik[20][11] = 3
        doik[20][11] = 1
        toik[20][11] = 4.5
        noik[20][11] = -0.010863577372367
        coik[20][12] = 3
        doik[20][12] = 2
        toik[20][12] = 5.0
        noik[20][12] = -0.022173365245954
        dijk[3][1] = 1
        tijk[3][1] = 0.0
        cijk[3][1] = 0.0
        eijk[3][1] = 0.0
        bijk[3][1] = 0.0
        gijk[3][1] = 0.0
        nijk[3][1] = -9.8038985517335E-03
        dijk[3][2] = 4
        tijk[3][2] = 1.85
        cijk[3][2] = 0.0
        eijk[3][2] = 0.0
        bijk[3][2] = 0.0
        gijk[3][2] = 0.0
        nijk[3][2] = 4.2487270143005E-04
        dijk[3][3] = 1
        tijk[3][3] = 7.85
        cijk[3][3] = 1.0
        eijk[3][3] = 0.5
        bijk[3][3] = 1.0
        gijk[3][3] = 0.5
        nijk[3][3] = -0.034800214576142
        dijk[3][4] = 2
        tijk[3][4] = 5.4
        cijk[3][4] = 1.0
        eijk[3][4] = 0.5
        bijk[3][4] = 1.0
        gijk[3][4] = 0.5
        nijk[3][4] = -0.13333813013896
        dijk[3][5] = 2
        tijk[3][5] = 0.0
        cijk[3][5] = 0.25
        eijk[3][5] = 0.5
        bijk[3][5] = 2.5
        gijk[3][5] = 0.5
        nijk[3][5] = -0.011993694974627
        dijk[3][6] = 2
        tijk[3][6] = 0.75
        cijk[3][6] = 0.0
        eijk[3][6] = 0.5
        bijk[3][6] = 3.0
        gijk[3][6] = 0.5
        nijk[3][6] = 0.069243379775168
        dijk[3][7] = 2
        tijk[3][7] = 2.8
        cijk[3][7] = 0.0
        eijk[3][7] = 0.5
        bijk[3][7] = 3.0
        gijk[3][7] = 0.5
        nijk[3][7] = -0.31022508148249
        dijk[3][8] = 2
        tijk[3][8] = 4.45
        cijk[3][8] = 0.0
        eijk[3][8] = 0.5
        bijk[3][8] = 3.0
        gijk[3][8] = 0.5
        nijk[3][8] = 0.24495491753226
        dijk[3][9] = 3
        tijk[3][9] = 4.25
        cijk[3][9] = 0.0
        eijk[3][9] = 0.5
        bijk[3][9] = 3.0
        gijk[3][9] = 0.5
        nijk[3][9] = 0.22369816716981
        dijk[4][1] = 1
        tijk[4][1] = 2.6
        cijk[4][1] = 0.0
        eijk[4][1] = 0.0
        bijk[4][1] = 0.0
        gijk[4][1] = 0.0
        nijk[4][1] = -0.10859387354942
        dijk[4][2] = 2
        tijk[4][2] = 1.95
        cijk[4][2] = 0.0
        eijk[4][2] = 0.0
        bijk[4][2] = 0.0
        gijk[4][2] = 0.0
        nijk[4][2] = 0.080228576727389
        dijk[4][3] = 3
        tijk[4][3] = 0.0
        cijk[4][3] = 0.0
        eijk[4][3] = 0.0
        bijk[4][3] = 0.0
        gijk[4][3] = 0.0
        nijk[4][3] = -9.3303985115717E-03
        dijk[4][4] = 1
        tijk[4][4] = 3.95
        cijk[4][4] = 1.0
        eijk[4][4] = 0.5
        bijk[4][4] = 1.0
        gijk[4][4] = 0.5
        nijk[4][4] = 0.040989274005848
        dijk[4][5] = 2
        tijk[4][5] = 7.95
        cijk[4][5] = 0.5
        eijk[4][5] = 0.5
        bijk[4][5] = 2.0
        gijk[4][5] = 0.5
        nijk[4][5] = -0.24338019772494
        dijk[4][6] = 3
        tijk[4][6] = 8.0
        cijk[4][6] = 0.0
        eijk[4][6] = 0.5
        bijk[4][6] = 3.0
        gijk[4][6] = 0.5
    }

    private fun setup5() {
        nijk[4][6] = 0.23855347281124
        dijk[1][1] = 3
        tijk[1][1] = 0.65
        cijk[1][1] = 0.0
        eijk[1][1] = 0.0
        bijk[1][1] = 0.0
        gijk[1][1] = 0.0
        nijk[1][1] = -8.0926050298746E-04
        dijk[1][2] = 4
        tijk[1][2] = 1.55
        cijk[1][2] = 0.0
        eijk[1][2] = 0.0
        bijk[1][2] = 0.0
        gijk[1][2] = 0.0
        nijk[1][2] = -7.5381925080059E-04
        dijk[1][3] = 1
        tijk[1][3] = 3.1
        cijk[1][3] = 1.0
        eijk[1][3] = 0.5
        bijk[1][3] = 1.0
        gijk[1][3] = 0.5
        nijk[1][3] = -0.041618768891219
        dijk[1][4] = 2
        tijk[1][4] = 5.9
        cijk[1][4] = 1.0
        eijk[1][4] = 0.5
        bijk[1][4] = 1.0
        gijk[1][4] = 0.5
        nijk[1][4] = -0.23452173681569
        dijk[1][5] = 2
        tijk[1][5] = 7.05
        cijk[1][5] = 1.0
        eijk[1][5] = 0.5
        bijk[1][5] = 1.0
        gijk[1][5] = 0.5
        nijk[1][5] = 0.14003840584586
        dijk[1][6] = 2
        tijk[1][6] = 3.35
        cijk[1][6] = 0.875
        eijk[1][6] = 0.5
        bijk[1][6] = 1.25
        gijk[1][6] = 0.5
        nijk[1][6] = 0.063281744807738
        dijk[1][7] = 2
        tijk[1][7] = 1.2
        cijk[1][7] = 0.75
        eijk[1][7] = 0.5
        bijk[1][7] = 1.5
        gijk[1][7] = 0.5
        nijk[1][7] = -0.034660425848809
        dijk[1][8] = 2
        tijk[1][8] = 5.8
        cijk[1][8] = 0.5
        eijk[1][8] = 0.5
        bijk[1][8] = 2.0
        gijk[1][8] = 0.5
        nijk[1][8] = -0.23918747334251
        dijk[1][9] = 2
        tijk[1][9] = 2.7
        cijk[1][9] = 0.0
        eijk[1][9] = 0.5
        bijk[1][9] = 3.0
        gijk[1][9] = 0.5
        nijk[1][9] = 1.9855255066891E-03
        dijk[1][10] = 3
        tijk[1][10] = 0.45
        cijk[1][10] = 0.0
        eijk[1][10] = 0.5
        bijk[1][10] = 3.0
        gijk[1][10] = 0.5
        nijk[1][10] = 6.1777746171555
        dijk[1][11] = 3
        tijk[1][11] = 0.55
        cijk[1][11] = 0.0
        eijk[1][11] = 0.5
        bijk[1][11] = 3.0
        gijk[1][11] = 0.5
        nijk[1][11] = -6.9575358271105
        dijk[1][12] = 3
        tijk[1][12] = 1.95
        cijk[1][12] = 0.0
        eijk[1][12] = 0.5
        bijk[1][12] = 3.0
        gijk[1][12] = 0.5
        nijk[1][12] = 1.0630185306388
        dijk[2][1] = 3
        tijk[2][1] = 1.85
        cijk[2][1] = 0.0
        eijk[2][1] = 0.0
        bijk[2][1] = 0.0
        gijk[2][1] = 0.0
        nijk[2][1] = 0.013746429958576
        dijk[2][2] = 3
        tijk[2][2] = 3.95
        cijk[2][2] = 0.0
        eijk[2][2] = 0.0
        bijk[2][2] = 0.0
        gijk[2][2] = 0.0
        nijk[2][2] = -7.4425012129552E-03
        dijk[2][3] = 4
        tijk[2][3] = 0.0
        cijk[2][3] = 0.0
        eijk[2][3] = 0.0
        bijk[2][3] = 0.0
        gijk[2][3] = 0.0
        nijk[2][3] = -4.5516600213685E-03
        dijk[2][4] = 4
        tijk[2][4] = 1.85
        cijk[2][4] = 0.0
        eijk[2][4] = 0.0
        bijk[2][4] = 0.0
        gijk[2][4] = 0.0
        nijk[2][4] = -5.4546603350237E-03
        dijk[2][5] = 4
        tijk[2][5] = 3.85
        cijk[2][5] = 0.0
        eijk[2][5] = 0.0
        bijk[2][5] = 0.0
        gijk[2][5] = 0.0
        nijk[2][5] = 2.3682016824471E-03
        dijk[2][6] = 1
        tijk[2][6] = 5.25
        cijk[2][6] = 0.25
        eijk[2][6] = 0.5
        bijk[2][6] = 0.75
        gijk[2][6] = 0.5
        nijk[2][6] = 0.18007763721438
        dijk[2][7] = 1
        tijk[2][7] = 3.85
        cijk[2][7] = 0.25
        eijk[2][7] = 0.5
        bijk[2][7] = 1.0
        gijk[2][7] = 0.5
        nijk[2][7] = -0.44773942932486
        dijk[2][8] = 1
        tijk[2][8] = 0.2
        cijk[2][8] = 0.0
        eijk[2][8] = 0.5
        bijk[2][8] = 2.0
        gijk[2][8] = 0.5
        nijk[2][8] = 0.0193273748882
        dijk[2][9] = 2
        tijk[2][9] = 6.5
        cijk[2][9] = 0.0
        eijk[2][9] = 0.5
        bijk[2][9] = 3.0
        gijk[2][9] = 0.5
        nijk[2][9] = -0.30632197804624
        dijk[5][1] = 2
        tijk[5][1] = 1.85
    }

    private fun setup6() {
        cijk[5][1] = 0.0
        eijk[5][1] = 0.0
        bijk[5][1] = 0.0
        gijk[5][1] = 0.0
        nijk[5][1] = 0.28661625028399
        dijk[5][2] = 3
        tijk[5][2] = 1.4
        cijk[5][2] = 0.0
        eijk[5][2] = 0.0
        bijk[5][2] = 0.0
        gijk[5][2] = 0.0
        nijk[5][2] = -0.10919833861247
        dijk[5][3] = 1
        tijk[5][3] = 3.2
        cijk[5][3] = 0.25
        eijk[5][3] = 0.5
        bijk[5][3] = 0.75
        gijk[5][3] = 0.5
        nijk[5][3] = -1.137403208227
        dijk[5][4] = 1
        tijk[5][4] = 2.5
        cijk[5][4] = 0.25
        eijk[5][4] = 0.5
        bijk[5][4] = 1.0
        gijk[5][4] = 0.5
        nijk[5][4] = 0.76580544237358
        dijk[5][5] = 1
        tijk[5][5] = 8.0
        cijk[5][5] = 0.0
        eijk[5][5] = 0.5
        bijk[5][5] = 2.0
        gijk[5][5] = 0.5
        nijk[5][5] = 4.2638000926819E-03
        dijk[5][6] = 2
        tijk[5][6] = 3.75
        cijk[5][6] = 0.0
        eijk[5][6] = 0.5
        bijk[5][6] = 3.0
        gijk[5][6] = 0.5
        nijk[5][6] = 0.17673538204534
        dijk[6][1] = 2
        tijk[6][1] = 0.0
        cijk[6][1] = 0.0
        eijk[6][1] = 0.0
        bijk[6][1] = 0.0
        gijk[6][1] = 0.0
        nijk[6][1] = -0.47376518126608
        dijk[6][2] = 2
        tijk[6][2] = 0.05
        cijk[6][2] = 0.0
        eijk[6][2] = 0.0
        bijk[6][2] = 0.0
        gijk[6][2] = 0.0
        nijk[6][2] = 0.48961193461001
        dijk[6][3] = 3
        tijk[6][3] = 0.0
        cijk[6][3] = 0.0
        eijk[6][3] = 0.0
        bijk[6][3] = 0.0
        gijk[6][3] = 0.0
        nijk[6][3] = -5.7011062090535E-03
        dijk[6][4] = 1
        tijk[6][4] = 3.65
        cijk[6][4] = 1.0
        eijk[6][4] = 0.5
        bijk[6][4] = 1.0
        gijk[6][4] = 0.5
        nijk[6][4] = -0.1996682004132
        dijk[6][5] = 2
        tijk[6][5] = 4.9
        cijk[6][5] = 1.0
        eijk[6][5] = 0.5
        bijk[6][5] = 1.0
        gijk[6][5] = 0.5
        nijk[6][5] = -0.69411103101723
        dijk[6][6] = 2
        tijk[6][6] = 4.45
        cijk[6][6] = 0.875
        eijk[6][6] = 0.5
        bijk[6][6] = 1.25
        gijk[6][6] = 0.5
        nijk[6][6] = 0.69226192739021
        dijk[7][1] = 1
        tijk[7][1] = 2.0
        cijk[7][1] = 0.0
        eijk[7][1] = 0.0
        bijk[7][1] = 0.0
        gijk[7][1] = 0.0
        nijk[7][1] = -0.25157134971934
        dijk[7][2] = 3
        tijk[7][2] = -1.0
        cijk[7][2] = 0.0
        eijk[7][2] = 0.0
        bijk[7][2] = 0.0
        gijk[7][2] = 0.0
        nijk[7][2] = -6.2203841111983E-03
        dijk[7][3] = 3
        tijk[7][3] = 1.75
        cijk[7][3] = 0.0
        eijk[7][3] = 0.0
        bijk[7][3] = 0.0
        gijk[7][3] = 0.0
        nijk[7][3] = 0.088850315184396
        dijk[7][4] = 4
        tijk[7][4] = 1.4
        cijk[7][4] = 0.0
        eijk[7][4] = 0.0
        bijk[7][4] = 0.0
        gijk[7][4] = 0.0
        nijk[7][4] = -0.035592212573239
        dijk[10][1] = 1
        tijk[10][1] = 1.0
        cijk[10][1] = 0.0
        eijk[10][1] = 0.0
        bijk[10][1] = 0.0
        gijk[10][1] = 0.0
        nijk[10][1] = 2.5574776844118
        dijk[10][2] = 1
        tijk[10][2] = 1.55
        cijk[10][2] = 0.0
        eijk[10][2] = 0.0
        bijk[10][2] = 0.0
        gijk[10][2] = 0.0
        nijk[10][2] = -7.9846357136353
        dijk[10][3] = 1
        tijk[10][3] = 1.7
        cijk[10][3] = 0.0
        eijk[10][3] = 0.0
        bijk[10][3] = 0.0
        gijk[10][3] = 0.0
        nijk[10][3] = 4.7859131465806
        dijk[10][4] = 2
        tijk[10][4] = 0.25
        cijk[10][4] = 0.0
        eijk[10][4] = 0.0
        bijk[10][4] = 0.0
        gijk[10][4] = 0.0
        nijk[10][4] = -0.73265392369587
        dijk[10][5] = 2
        tijk[10][5] = 1.35
        cijk[10][5] = 0.0
        eijk[10][5] = 0.0
        bijk[10][5] = 0.0
        gijk[10][5] = 0.0
        nijk[10][5] = 1.3805471345312
        dijk[10][6] = 3
        tijk[10][6] = 0.0
        cijk[10][6] = 0.0
        eijk[10][6] = 0.0
        bijk[10][6] = 0.0
    }

    private fun setup7() {
        gijk[10][6] = 0.0
        nijk[10][6] = 0.28349603476365
        dijk[10][7] = 3
        tijk[10][7] = 1.25
        cijk[10][7] = 0.0
        eijk[10][7] = 0.0
        bijk[10][7] = 0.0
        gijk[10][7] = 0.0
        nijk[10][7] = -0.49087385940425
        dijk[10][8] = 4
        tijk[10][8] = 0.0
        cijk[10][8] = 0.0
        eijk[10][8] = 0.0
        bijk[10][8] = 0.0
        gijk[10][8] = 0.0
        nijk[10][8] = -0.10291888921447
        dijk[10][9] = 4
        tijk[10][9] = 0.7
        cijk[10][9] = 0.0
        eijk[10][9] = 0.0
        bijk[10][9] = 0.0
        gijk[10][9] = 0.0
        nijk[10][9] = 0.11836314681968
        dijk[10][10] = 4
        tijk[10][10] = 5.4
        cijk[10][10] = 0.0
        eijk[10][10] = 0.0
        bijk[10][10] = 0.0
        gijk[10][10] = 0.0
        nijk[10][10] = 5.5527385721943E-05
        fij[1][2] = 1.0
        fij[1][3] = 1.0
        fij[1][4] = 1.0
        fij[1][5] = 1.0
        fij[2][3] = 1.0
        fij[2][4] = 1.0
        fij[1][15] = 1.0
        fij[1][6] = 0.771035405688
        fij[1][7] = 1.0
        fij[4][5] = 0.13042476515
        fij[4][6] = 0.260632376098
        fij[4][7] = 0.281570073085
        fij[5][6] = -0.0551609771024
        fij[5][7] = 0.0312572600489
        fij[6][7] = -0.0551240293009
        for (i in 1..MaxFlds) {
        mNumb[i][i] = -1
        for (j in i + 1..MaxFlds) {
        fij[j][i] = fij[i][j]
        mNumb[i][j] = -1
        mNumb[j][i] = -1
        }
        }
        mNumb[1][2] = 3
        mNumb[1][3] = 4
        mNumb[1][4] = 1
        mNumb[1][5] = 2
        mNumb[1][6] = 10
        mNumb[1][7] = 10
        mNumb[1][15] = 7
        mNumb[2][3] = 5
        mNumb[2][4] = 6
        mNumb[4][5] = 10
        mNumb[4][6] = 10
        mNumb[4][7] = 10
        mNumb[5][6] = 10
        mNumb[5][7] = 10
        mNumb[6][7] = 10
        n0i[1][3] = 4.00088
        n0i[1][4] = 0.76315
        n0i[1][5] = 0.0046
        n0i[1][6] = 8.74432
        n0i[1][7] = -4.46921
        n0i[1][1] = 29.83843397
        n0i[1][2] = -15999.69151
        n0i[2][3] = 3.50031
        n0i[2][4] = 0.13732
        n0i[2][5] = -0.1466
        n0i[2][6] = 0.90066
        n0i[2][7] = 0.0
        n0i[2][1] = 17.56770785
        n0i[2][2] = -2801.729072
        n0i[3][3] = 3.50002
        n0i[3][4] = 2.04452
        n0i[3][5] = -1.06044
        n0i[3][6] = 2.03366
        n0i[3][7] = 0.01393
        n0i[3][1] = 20.65844696
        n0i[3][2] = -4902.171516
        n0i[4][3] = 4.00263
        n0i[4][4] = 4.33939
        n0i[4][5] = 1.23722
        n0i[4][6] = 13.1974
        n0i[4][7] = -6.01989
        n0i[4][1] = 36.73005938
        n0i[4][2] = -23639.65301
        n0i[5][3] = 4.02939
        n0i[5][4] = 6.60569
        n0i[5][5] = 3.197
        n0i[5][6] = 19.1921
        n0i[5][7] = -8.37267
        n0i[5][1] = 44.70909619
        n0i[5][2] = -31236.63551
        n0i[6][3] = 4.06714
        n0i[6][4] = 8.97575
        n0i[6][5] = 5.25156
        n0i[6][6] = 25.1423
        n0i[6][7] = 16.1388
        n0i[6][1] = 34.30180349
        n0i[6][2] = -38525.50276
        n0i[7][3] = 4.33944
        n0i[7][4] = 9.44893
        n0i[7][5] = 6.89406
        n0i[7][6] = 24.4618
        n0i[7][7] = 14.7824
        n0i[7][1] = 36.53237783
        n0i[7][2] = -38957.80933
        n0i[8][3] = 4.0
        n0i[8][4] = 11.7618
        n0i[8][5] = 20.1101
        n0i[8][6] = 33.1688
        n0i[8][7] = 0.0
        n0i[8][1] = 43.17218626
        n0i[8][2] = -51198.30946
        n0i[9][3] = 4.0
        n0i[9][4] = 8.95043
        n0i[9][5] = 21.836
        n0i[9][6] = 33.4032
        n0i[9][7] = 0.0
        n0i[9][1] = 42.67837089
        n0i[9][2] = -45215.83
        n0i[10][3] = 4.0
        n0i[10][4] = 11.6977
        n0i[10][5] = 26.8142
        n0i[10][6] = 38.6164
        n0i[10][7] = 0.0
        n0i[10][1] = 46.99717188
        n0i[10][2] = -52746.83318
        n0i[11][3] = 4.0
        n0i[11][4] = 13.7266
        n0i[11][5] = 30.4707
        n0i[11][6] = 43.5561
        n0i[11][7] = 0.0
        n0i[11][1] = 52.07631631
        n0i[11][2] = -57104.81056
        n0i[12][3] = 4.0
        n0i[12][4] = 15.6865
        n0i[12][5] = 33.8029
        n0i[12][6] = 48.1731
        n0i[12][7] = 0.0
    }

    private fun setup8() {
        n0i[12][1] = 57.25830934
        n0i[12][2] = -60546.76385
        n0i[13][3] = 4.0
        n0i[13][4] = 18.0241
        n0i[13][5] = 38.1235
        n0i[13][6] = 53.3415
        n0i[13][7] = 0.0
        n0i[13][1] = 62.09646901
        n0i[13][2] = -66600.12837
        n0i[14][3] = 4.0
        n0i[14][4] = 21.0069
        n0i[14][5] = 43.4931
        n0i[14][6] = 58.3657
        n0i[14][7] = 0.0
        n0i[14][1] = 65.93909154
        n0i[14][2] = -74131.45483
        n0i[15][3] = 2.47906
        n0i[15][4] = 0.95806
        n0i[15][5] = 0.45444
        n0i[15][6] = 1.56039
        n0i[15][7] = -1.3756
        n0i[15][1] = 13.07520288
        n0i[15][2] = -5836.943696
        n0i[16][3] = 3.50146
        n0i[16][4] = 1.07558
        n0i[16][5] = 1.01334
        n0i[16][6] = 0.0
        n0i[16][7] = 0.0
        n0i[16][1] = 16.8017173
        n0i[16][2] = -2318.32269
        n0i[17][3] = 3.50055
        n0i[17][4] = 1.02865
        n0i[17][5] = 0.00493
        n0i[17][6] = 0.0
        n0i[17][7] = 0.0
        n0i[17][1] = 17.45786899
        n0i[17][2] = -2635.244116
        n0i[18][3] = 4.00392
        n0i[18][4] = 0.01059
        n0i[18][5] = 0.98763
        n0i[18][6] = 3.06904
        n0i[18][7] = 0.0
        n0i[18][1] = 21.57882705
        n0i[18][2] = -7766.733078
        n0i[19][3] = 4.0
        n0i[19][4] = 3.11942
        n0i[19][5] = 1.00243
        n0i[19][6] = 0.0
        n0i[19][7] = 0.0
        n0i[19][1] = 21.5830944
        n0i[19][2] = -6069.035869
        n0i[20][3] = 2.5
        n0i[20][4] = 0.0
        n0i[20][5] = 0.0
        n0i[20][6] = 0.0
        n0i[20][7] = 0.0
        n0i[20][1] = 10.04639507
        n0i[20][2] = -745.375
        n0i[21][3] = 2.5
        n0i[21][4] = 0.0
        n0i[21][5] = 0.0
        n0i[21][6] = 0.0
        n0i[21][7] = 0.0
        n0i[21][1] = 10.04639507
        n0i[21][2] = -745.375
        th0i[1][4] = 820.659
        th0i[1][5] = 178.41
        th0i[1][6] = 1062.82
        th0i[1][7] = 1090.53
        th0i[2][4] = 662.738
        th0i[2][5] = 680.562
        th0i[2][6] = 1740.06
        th0i[2][7] = 0.0
        th0i[3][4] = 919.306
        th0i[3][5] = 865.07
        th0i[3][6] = 483.553
        th0i[3][7] = 341.109
        th0i[4][4] = 559.314
        th0i[4][5] = 223.284
        th0i[4][6] = 1031.38
        th0i[4][7] = 1071.29
        th0i[5][4] = 479.856
        th0i[5][5] = 200.893
        th0i[5][6] = 955.312
        th0i[5][7] = 1027.29
        th0i[6][4] = 438.27
        th0i[6][5] = 198.018
        th0i[6][6] = 1905.02
        th0i[6][7] = 893.765
        th0i[7][4] = 468.27
        th0i[7][5] = 183.636
        th0i[7][6] = 1914.1
        th0i[7][7] = 903.185
        th0i[8][4] = 292.503
        th0i[8][5] = 910.237
        th0i[8][6] = 1919.37
        th0i[8][7] = 0.0
        th0i[9][4] = 178.67
        th0i[9][5] = 840.538
        th0i[9][6] = 1774.25
        th0i[9][7] = 0.0
        th0i[10][4] = 182.326
        th0i[10][5] = 859.207
        th0i[10][6] = 1826.59
        th0i[10][7] = 0.0
        th0i[11][4] = 169.789
        th0i[11][5] = 836.195
        th0i[11][6] = 1760.46
        th0i[11][7] = 0.0
        th0i[12][4] = 158.922
        th0i[12][5] = 815.064
        th0i[12][6] = 1693.07
        th0i[12][7] = 0.0
        th0i[13][4] = 156.854
        th0i[13][5] = 814.882
        th0i[13][6] = 1693.79
        th0i[13][7] = 0.0
        th0i[14][4] = 164.947
        th0i[14][5] = 836.264
        th0i[14][6] = 1750.24
        th0i[14][7] = 0.0
        th0i[15][4] = 228.734
        th0i[15][5] = 326.843
        th0i[15][6] = 1651.71
        th0i[15][7] = 1671.69
        th0i[16][4] = 2235.71
        th0i[16][5] = 1116.69
        th0i[16][6] = 0.0
        th0i[16][7] = 0.0
        th0i[17][4] = 1550.45
        th0i[17][5] = 704.525
        th0i[17][6] = 0.0
        th0i[17][7] = 0.0
        th0i[18][4] = 268.795
        th0i[18][5] = 1141.41
        th0i[18][6] = 2507.37
        th0i[18][7] = 0.0
        th0i[19][4] = 1833.63
        th0i[19][5] = 847.181
        th0i[19][6] = 0.0
        th0i[19][7] = 0.0
        th0i[20][4] = 0.0
        th0i[20][5] = 0.0
        th0i[20][6] = 0.0
        th0i[20][7] = 0.0
        th0i[21][4] = 0.0
        th0i[21][5] = 0.0
        th0i[21][6] = 0.0
        th0i[21][7] = 0.0
        bvij[1][2] = 0.998721377
    }

    private fun setup9() {
        gvij[1][2] = 1.013950311
        btij[1][2] = 0.99809883
        gtij[1][2] = 0.979273013
        bvij[1][3] = 0.999518072
        gvij[1][3] = 1.002806594
        btij[1][3] = 1.02262449
        gtij[1][3] = 0.975665369
        bvij[1][4] = 0.997547866
        gvij[1][4] = 1.006617867
        btij[1][4] = 0.996336508
        gtij[1][4] = 1.049707697
        bvij[1][5] = 1.00482707
        gvij[1][5] = 1.038470657
        btij[1][5] = 0.989680305
        gtij[1][5] = 1.098655531
        bvij[1][6] = 1.011240388
        gvij[1][6] = 1.054319053
        btij[1][6] = 0.980315756
        gtij[1][6] = 1.161117729
        bvij[1][7] = 0.979105972
        gvij[1][7] = 1.045375122
        btij[1][7] = 0.99417491
        gtij[1][7] = 1.171607691
        bvij[1][8] = 1.0
        gvij[1][8] = 1.343685343
        btij[1][8] = 1.0
        gtij[1][8] = 1.188899743
        bvij[1][9] = 0.94833012
        gvij[1][9] = 1.124508039
        btij[1][9] = 0.992127525
        gtij[1][9] = 1.249173968
        bvij[1][10] = 0.958015294
        gvij[1][10] = 1.052643846
        btij[1][10] = 0.981844797
        gtij[1][10] = 1.330570181
        bvij[1][11] = 0.962050831
        gvij[1][11] = 1.156655935
        btij[1][11] = 0.977431529
        gtij[1][11] = 1.379850328
        bvij[1][12] = 0.994740603
        gvij[1][12] = 1.116549372
        btij[1][12] = 0.957473785
        gtij[1][12] = 1.449245409
        bvij[1][13] = 1.002852287
        gvij[1][13] = 1.141895355
        btij[1][13] = 0.947716769
        gtij[1][13] = 1.528532478
        bvij[1][14] = 1.033086292
        gvij[1][14] = 1.146089637
        btij[1][14] = 0.937777823
        gtij[1][14] = 1.568231489
        bvij[1][15] = 1.0
        gvij[1][15] = 1.018702573
        btij[1][15] = 1.0
        gtij[1][15] = 1.352643115
        bvij[1][16] = 1.0
        gvij[1][16] = 1.0
        btij[1][16] = 1.0
        gtij[1][16] = 0.95
        bvij[1][17] = 0.997340772
        gvij[1][17] = 1.006102927
        btij[1][17] = 0.987411732
        gtij[1][17] = 0.987473033
        bvij[1][18] = 1.012783169
        gvij[1][18] = 1.585018334
        btij[1][18] = 1.063333913
        gtij[1][18] = 0.775810513
        bvij[1][19] = 1.012599087
        gvij[1][19] = 1.040161207
        btij[1][19] = 1.011090031
        gtij[1][19] = 0.961155729
        bvij[1][20] = 1.0
        gvij[1][20] = 0.881405683
        btij[1][20] = 1.0
        gtij[1][20] = 3.159776855
        bvij[1][21] = 1.034630259
        gvij[1][21] = 1.014678542
        btij[1][21] = 0.990954281
        gtij[1][21] = 0.989843388
        bvij[2][3] = 0.977794634
        gvij[2][3] = 1.047578256
        btij[2][3] = 1.005894529
        gtij[2][3] = 1.107654104
        bvij[2][4] = 0.978880168
        gvij[2][4] = 1.042352891
        btij[2][4] = 1.007671428
        gtij[2][4] = 1.098650964
        bvij[2][5] = 0.974424681
        gvij[2][5] = 1.081025408
        btij[2][5] = 1.002677329
        gtij[2][5] = 1.201264026
        bvij[2][6] = 0.98641583
        gvij[2][6] = 1.100576129
        btij[2][6] = 0.99286813
        gtij[2][6] = 1.284462634
        bvij[2][7] = 0.99608261
        gvij[2][7] = 1.146949309
        btij[2][7] = 0.994515234
        gtij[2][7] = 1.304886838
        bvij[2][8] = 1.0
        gvij[2][8] = 1.154135439
        btij[2][8] = 1.0
        gtij[2][8] = 1.38177077
        bvij[2][9] = 1.0
        gvij[2][9] = 1.078877166
        btij[2][9] = 1.0
        gtij[2][9] = 1.419029041
        bvij[2][10] = 1.0
        gvij[2][10] = 1.195952177
        btij[2][10] = 1.0
        gtij[2][10] = 1.472607971
        bvij[2][11] = 1.0
        gvij[2][11] = 1.40455409
        btij[2][11] = 1.0
        gtij[2][11] = 1.520975334
        bvij[2][12] = 1.0
        gvij[2][12] = 1.186067025
        btij[2][12] = 1.0
        gtij[2][12] = 1.733280051
        bvij[2][13] = 1.0
        gvij[2][13] = 1.100405929
        btij[2][13] = 0.95637945
        gtij[2][13] = 1.749119996
        bvij[2][14] = 1.0
        gvij[2][14] = 1.0
        btij[2][14] = 0.957934447
        gtij[2][14] = 1.822157123
        bvij[2][15] = 0.972532065
        gvij[2][15] = 0.970115357
        btij[2][15] = 0.946134337
        gtij[2][15] = 1.175696583
        bvij[2][16] = 0.99952177
        gvij[2][16] = 0.997082328
        btij[2][16] = 0.997190589
        gtij[2][16] = 0.995157044
        bvij[2][17] = 1.0
        gvij[2][17] = 1.008690943
        btij[2][17] = 1.0
        gtij[2][17] = 0.993425388
        bvij[2][18] = 1.0
        gvij[2][18] = 1.094749685
        btij[2][18] = 1.0
        gtij[2][18] = 0.968808467
        bvij[2][19] = 0.910394249
        gvij[2][19] = 1.256844157
        btij[2][19] = 1.004692366
        gtij[2][19] = 0.9601742
        bvij[2][20] = 0.969501055
        gvij[2][20] = 0.932629867
        btij[2][20] = 0.692868765
    }

    private fun setup10() {
        gtij[2][20] = 1.47183158
        bvij[2][21] = 1.004166412
        gvij[2][21] = 1.002212182
        btij[2][21] = 0.999069843
        gtij[2][21] = 0.990034831
        bvij[3][4] = 1.002525718
        gvij[3][4] = 1.032876701
        btij[3][4] = 1.013871147
        gtij[3][4] = 0.90094953
        bvij[3][5] = 0.996898004
        gvij[3][5] = 1.047596298
        btij[3][5] = 1.033620538
        gtij[3][5] = 0.908772477
        bvij[3][6] = 1.076551882
        gvij[3][6] = 1.081909003
        btij[3][6] = 1.023339824
        gtij[3][6] = 0.929982936
        bvij[3][7] = 1.174760923
        gvij[3][7] = 1.222437324
        btij[3][7] = 1.018171004
        gtij[3][7] = 0.911498231
        bvij[3][8] = 1.060793104
        gvij[3][8] = 1.116793198
        btij[3][8] = 1.019180957
        gtij[3][8] = 0.961218039
        bvij[3][9] = 1.024311498
        gvij[3][9] = 1.068406078
        btij[3][9] = 1.027000795
        gtij[3][9] = 0.979217302
        bvij[3][10] = 1.0
        gvij[3][10] = 0.851343711
        btij[3][10] = 1.0
        gtij[3][10] = 1.038675574
        bvij[3][11] = 1.205469976
        gvij[3][11] = 1.164585914
        btij[3][11] = 1.011806317
        gtij[3][11] = 1.046169823
        bvij[3][12] = 1.026169373
        gvij[3][12] = 1.104043935
        btij[3][12] = 1.02969078
        gtij[3][12] = 1.074455386
        bvij[3][13] = 1.0
        gvij[3][13] = 0.973386152
        btij[3][13] = 1.00768862
        gtij[3][13] = 1.140671202
        bvij[3][14] = 1.000151132
        gvij[3][14] = 1.183394668
        btij[3][14] = 1.02002879
        gtij[3][14] = 1.145512213
        bvij[3][15] = 0.904142159
        gvij[3][15] = 1.15279255
        btij[3][15] = 0.942320195
        gtij[3][15] = 1.782924792
        bvij[3][16] = 1.0
        gvij[3][16] = 1.0
        btij[3][16] = 1.0
        gtij[3][16] = 1.0
        bvij[3][17] = 1.0
        gvij[3][17] = 1.0
        btij[3][17] = 1.0
        gtij[3][17] = 1.0
        bvij[3][18] = 0.949055959
        gvij[3][18] = 1.542328793
        btij[3][18] = 0.997372205
        gtij[3][18] = 0.775453996
        bvij[3][19] = 0.906630564
        gvij[3][19] = 1.024085837
        btij[3][19] = 1.016034583
        gtij[3][19] = 0.92601888
        bvij[3][20] = 0.846647561
        gvij[3][20] = 0.864141549
        btij[3][20] = 0.76837763
        gtij[3][20] = 3.207456948
        bvij[3][21] = 1.008392428
        gvij[3][21] = 1.029205465
        btij[3][21] = 0.996512863
        gtij[3][21] = 1.050971635
        bvij[4][5] = 0.997607277
        gvij[4][5] = 1.00303472
        btij[4][5] = 0.996199694
        gtij[4][5] = 1.01473019
        bvij[4][6] = 1.0
        gvij[4][6] = 1.006616886
        btij[4][6] = 1.0
        gtij[4][6] = 1.033283811
        bvij[4][7] = 0.999157205
        gvij[4][7] = 1.006179146
        btij[4][7] = 0.999130554
        gtij[4][7] = 1.034832749
        bvij[4][8] = 1.0
        gvij[4][8] = 1.045439935
        btij[4][8] = 1.0
        gtij[4][8] = 1.021150247
        bvij[4][9] = 0.993851009
        gvij[4][9] = 1.026085655
        btij[4][9] = 0.998688946
        gtij[4][9] = 1.066665676
        bvij[4][10] = 1.0
        gvij[4][10] = 1.169701102
        btij[4][10] = 1.0
        gtij[4][10] = 1.092177796
        bvij[4][11] = 1.0
        gvij[4][11] = 1.057666085
        btij[4][11] = 1.0
        gtij[4][11] = 1.134532014
        bvij[4][12] = 1.007469726
        gvij[4][12] = 1.071917985
        btij[4][12] = 0.984068272
        gtij[4][12] = 1.168636194
        bvij[4][13] = 1.0
        gvij[4][13] = 1.14353473
        btij[4][13] = 1.0
        gtij[4][13] = 1.05603303
        bvij[4][14] = 0.995676258
        gvij[4][14] = 1.098361281
        btij[4][14] = 0.970918061
        gtij[4][14] = 1.237191558
        bvij[4][15] = 0.925367171
        gvij[4][15] = 1.10607204
        btij[4][15] = 0.932969831
        gtij[4][15] = 1.902008495
        bvij[4][16] = 1.0
        gvij[4][16] = 1.0
        btij[4][16] = 1.0
        gtij[4][16] = 1.0
        bvij[4][17] = 1.0
        gvij[4][17] = 1.201417898
        btij[4][17] = 1.0
        gtij[4][17] = 1.069224728
        bvij[4][18] = 1.0
        gvij[4][18] = 1.0
        btij[4][18] = 1.0
        gtij[4][18] = 1.0
        bvij[4][19] = 1.010817909
        gvij[4][19] = 1.030988277
        btij[4][19] = 0.990197354
        gtij[4][19] = 0.90273666
        bvij[4][20] = 1.0
        gvij[4][20] = 1.0
        btij[4][20] = 1.0
        gtij[4][20] = 1.0
        bvij[4][21] = 1.0
        gvij[4][21] = 1.0
        btij[4][21] = 1.0
        gtij[4][21] = 1.0
        bvij[5][6] = 0.999243146
        gvij[5][6] = 1.001156119
        btij[5][6] = 0.998012298
        gtij[5][6] = 1.005250774
        bvij[5][7] = 0.999795868
    }

    private fun setup11() {
        gvij[5][7] = 1.003264179
        btij[5][7] = 1.000310289
        gtij[5][7] = 1.007392782
        bvij[5][8] = 1.040459289
        gvij[5][8] = 0.999432118
        btij[5][8] = 0.994364425
        gtij[5][8] = 1.0032695
        bvij[5][9] = 1.044919431
        gvij[5][9] = 1.019921513
        btij[5][9] = 0.996484021
        gtij[5][9] = 1.008344412
        bvij[5][10] = 1.0
        gvij[5][10] = 1.057872566
        btij[5][10] = 1.0
        gtij[5][10] = 1.025657518
        bvij[5][11] = 1.0
        gvij[5][11] = 1.079648053
        btij[5][11] = 1.0
        gtij[5][11] = 1.050044169
        bvij[5][12] = 1.0
        gvij[5][12] = 1.102764612
        btij[5][12] = 1.0
        gtij[5][12] = 1.063694129
        bvij[5][13] = 1.0
        gvij[5][13] = 1.199769134
        btij[5][13] = 1.0
        gtij[5][13] = 1.109973833
        bvij[5][14] = 0.984104227
        gvij[5][14] = 1.053040574
        btij[5][14] = 0.985331233
        gtij[5][14] = 1.140905252
        bvij[5][15] = 1.0
        gvij[5][15] = 1.07400611
        btij[5][15] = 1.0
        gtij[5][15] = 2.308215191
        bvij[5][16] = 1.0
        gvij[5][16] = 1.0
        btij[5][16] = 1.0
        gtij[5][16] = 1.0
        bvij[5][17] = 1.0
        gvij[5][17] = 1.108143673
        btij[5][17] = 1.0
        gtij[5][17] = 1.197564208
        bvij[5][18] = 1.0
        gvij[5][18] = 1.011759763
        btij[5][18] = 1.0
        gtij[5][18] = 0.600340961
        bvij[5][19] = 0.936811219
        gvij[5][19] = 1.010593999
        btij[5][19] = 0.992573556
        gtij[5][19] = 0.905829247
        bvij[5][20] = 1.0
        gvij[5][20] = 1.0
        btij[5][20] = 1.0
        gtij[5][20] = 1.0
        bvij[5][21] = 1.0
        gvij[5][21] = 1.0
        btij[5][21] = 1.0
        gtij[5][21] = 1.0
        bvij[6][7] = 0.999120311
        gvij[6][7] = 1.00041444
        btij[6][7] = 0.999922459
        gtij[6][7] = 1.001432824
        bvij[6][8] = 1.0
        gvij[6][8] = 1.002284353
        btij[6][8] = 1.0
        gtij[6][8] = 1.001835788
        bvij[6][9] = 1.0
        gvij[6][9] = 1.002779804
        btij[6][9] = 1.0
        gtij[6][9] = 1.002495889
        bvij[6][10] = 1.0
        gvij[6][10] = 1.010493989
        btij[6][10] = 1.0
        gtij[6][10] = 1.006018054
        bvij[6][11] = 1.0
        gvij[6][11] = 1.021668316
        btij[6][11] = 1.0
        gtij[6][11] = 1.00988576
        bvij[6][12] = 1.0
        gvij[6][12] = 1.032807063
        btij[6][12] = 1.0
        gtij[6][12] = 1.013945424
        bvij[6][13] = 1.0
        gvij[6][13] = 1.047298475
        btij[6][13] = 1.0
        gtij[6][13] = 1.017817492
        bvij[6][14] = 1.0
        gvij[6][14] = 1.060243344
        btij[6][14] = 1.0
        gtij[6][14] = 1.021624748
        bvij[6][15] = 1.0
        gvij[6][15] = 1.147595688
        btij[6][15] = 1.0
        gtij[6][15] = 1.895305393
        bvij[6][16] = 1.0
        gvij[6][16] = 1.0
        btij[6][16] = 1.0
        gtij[6][16] = 1.0
        bvij[6][17] = 1.0
        gvij[6][17] = 1.087272232
        btij[6][17] = 1.0
        gtij[6][17] = 1.161390082
        bvij[6][18] = 1.0
        gvij[6][18] = 1.0
        btij[6][18] = 1.0
        gtij[6][18] = 1.0
        bvij[6][19] = 1.012994431
        gvij[6][19] = 0.988591117
        btij[6][19] = 0.974550548
        gtij[6][19] = 0.937130844
        bvij[6][20] = 1.0
        gvij[6][20] = 1.0
        btij[6][20] = 1.0
        gtij[6][20] = 1.0
        bvij[6][21] = 1.0
        gvij[6][21] = 1.0
        btij[6][21] = 1.0
        gtij[6][21] = 1.0
        bvij[7][8] = 1.0
        gvij[7][8] = 1.002728434
        btij[7][8] = 1.0
        gtij[7][8] = 1.000792201
        bvij[7][9] = 1.0
        gvij[7][9] = 1.01815965
        btij[7][9] = 1.0
        gtij[7][9] = 1.00214364
        bvij[7][10] = 1.0
        gvij[7][10] = 1.034995284
        btij[7][10] = 1.0
        gtij[7][10] = 1.00915706
        bvij[7][11] = 1.0
        gvij[7][11] = 1.019174227
        btij[7][11] = 1.0
        gtij[7][11] = 1.021283378
        bvij[7][12] = 1.0
        gvij[7][12] = 1.046905515
        btij[7][12] = 1.0
        gtij[7][12] = 1.033180106
        bvij[7][13] = 1.0
        gvij[7][13] = 1.049219137
        btij[7][13] = 1.0
        gtij[7][13] = 1.014096448
        bvij[7][14] = 0.976951968
        gvij[7][14] = 1.027845529
        btij[7][14] = 0.993688386
        gtij[7][14] = 1.076466918
        bvij[7][15] = 1.0
        gvij[7][15] = 1.232939523
        btij[7][15] = 1.0
    }

    private fun setup12() {
        gtij[7][15] = 2.509259945
        bvij[7][16] = 1.0
        gvij[7][16] = 1.0
        btij[7][16] = 1.0
        gtij[7][16] = 1.0
        bvij[7][17] = 1.0
        gvij[7][17] = 1.084740904
        btij[7][17] = 1.0
        gtij[7][17] = 1.173916162
        bvij[7][18] = 1.0
        gvij[7][18] = 1.223638763
        btij[7][18] = 1.0
        gtij[7][18] = 0.615512682
        bvij[7][19] = 0.908113163
        gvij[7][19] = 1.033366041
        btij[7][19] = 0.985962886
        gtij[7][19] = 0.926156602
        bvij[7][20] = 1.0
        gvij[7][20] = 1.0
        btij[7][20] = 1.0
        gtij[7][20] = 1.0
        bvij[7][21] = 1.0
        gvij[7][21] = 1.214638734
        btij[7][21] = 1.0
        gtij[7][21] = 1.245039498
        bvij[8][9] = 1.0
        gvij[8][9] = 1.000024335
        btij[8][9] = 1.0
        gtij[8][9] = 1.000050537
        bvij[8][10] = 1.0
        gvij[8][10] = 1.002995876
        btij[8][10] = 1.0
        gtij[8][10] = 1.001204174
        bvij[8][11] = 1.0
        gvij[8][11] = 1.009928206
        btij[8][11] = 1.0
        gtij[8][11] = 1.003194615
        bvij[8][12] = 1.0
        gvij[8][12] = 1.017880545
        btij[8][12] = 1.0
        gtij[8][12] = 1.00564748
        bvij[8][13] = 1.0
        gvij[8][13] = 1.028994325
        btij[8][13] = 1.0
        gtij[8][13] = 1.008191499
        bvij[8][14] = 1.0
        gvij[8][14] = 1.039372957
        btij[8][14] = 1.0
        gtij[8][14] = 1.010825138
        bvij[8][15] = 1.0
        gvij[8][15] = 1.184340443
        btij[8][15] = 1.0
        gtij[8][15] = 1.996386669
        bvij[8][16] = 1.0
        gvij[8][16] = 1.0
        btij[8][16] = 1.0
        gtij[8][16] = 1.0
        bvij[8][17] = 1.0
        gvij[8][17] = 1.116694577
        btij[8][17] = 1.0
        gtij[8][17] = 1.199326059
        bvij[8][18] = 1.0
        gvij[8][18] = 1.0
        btij[8][18] = 1.0
        gtij[8][18] = 1.0
        bvij[8][19] = 1.0
        gvij[8][19] = 0.835763343
        btij[8][19] = 1.0
        gtij[8][19] = 0.982651529
        bvij[8][20] = 1.0
        gvij[8][20] = 1.0
        btij[8][20] = 1.0
        gtij[8][20] = 1.0
        bvij[8][21] = 1.0
        gvij[8][21] = 1.0
        btij[8][21] = 1.0
        gtij[8][21] = 1.0
        bvij[9][10] = 1.0
        gvij[9][10] = 1.002480637
        btij[9][10] = 1.0
        gtij[9][10] = 1.000761237
        bvij[9][11] = 1.0
        gvij[9][11] = 1.008972412
        btij[9][11] = 1.0
        gtij[9][11] = 1.002441051
        bvij[9][12] = 1.0
        gvij[9][12] = 1.069223964
        btij[9][12] = 1.0
        gtij[9][12] = 1.016422347
        bvij[9][13] = 1.0
        gvij[9][13] = 1.034910633
        btij[9][13] = 1.0
        gtij[9][13] = 1.103421755
        bvij[9][14] = 1.0
        gvij[9][14] = 1.016370338
        btij[9][14] = 1.0
        gtij[9][14] = 1.049035838
        bvij[9][15] = 1.0
        gvij[9][15] = 1.188334783
        btij[9][15] = 1.0
        gtij[9][15] = 2.013859174
        bvij[9][16] = 1.0
        gvij[9][16] = 1.0
        btij[9][16] = 1.0
        gtij[9][16] = 1.0
        bvij[9][17] = 1.0
        gvij[9][17] = 1.119954454
        btij[9][17] = 1.0
        gtij[9][17] = 1.206043295
        bvij[9][18] = 1.0
        gvij[9][18] = 0.95667731
        btij[9][18] = 1.0
        gtij[9][18] = 0.447666011
        bvij[9][19] = 0.984613203
        gvij[9][19] = 1.076539234
        btij[9][19] = 0.962006651
        gtij[9][19] = 0.959065662
        bvij[9][20] = 1.0
        gvij[9][20] = 1.0
        btij[9][20] = 1.0
        gtij[9][20] = 1.0
        bvij[9][21] = 1.0
        gvij[9][21] = 1.0
        btij[9][21] = 1.0
        gtij[9][21] = 1.0
        bvij[10][11] = 1.0
        gvij[10][11] = 1.001508227
        btij[10][11] = 1.0
        gtij[10][11] = 0.999762786
        bvij[10][12] = 1.0
        gvij[10][12] = 1.006268954
        btij[10][12] = 1.0
        gtij[10][12] = 1.001633952
        bvij[10][13] = 1.0
        gvij[10][13] = 1.02076168
        btij[10][13] = 1.0
        gtij[10][13] = 1.055369591
        bvij[10][14] = 1.001516371
        gvij[10][14] = 1.013511439
        btij[10][14] = 0.99764101
        gtij[10][14] = 1.028939539
        bvij[10][15] = 1.0
        gvij[10][15] = 1.243461678
        btij[10][15] = 1.0
        gtij[10][15] = 3.021197546
        bvij[10][16] = 1.0
        gvij[10][16] = 1.0
        btij[10][16] = 1.0
        gtij[10][16] = 1.0
        bvij[10][17] = 1.0
    }

    private fun setup13() {
        gvij[10][17] = 1.155145836
        btij[10][17] = 1.0
        gtij[10][17] = 1.233272781
        bvij[10][18] = 1.0
        gvij[10][18] = 1.170217596
        btij[10][18] = 1.0
        gtij[10][18] = 0.569681333
        bvij[10][19] = 0.754473958
        gvij[10][19] = 1.339283552
        btij[10][19] = 0.985891113
        gtij[10][19] = 0.956075596
        bvij[10][20] = 1.0
        gvij[10][20] = 1.0
        btij[10][20] = 1.0
        gtij[10][20] = 1.0
        bvij[10][21] = 1.0
        gvij[10][21] = 1.0
        btij[10][21] = 1.0
        gtij[10][21] = 1.0
        bvij[11][12] = 1.0
        gvij[11][12] = 1.006767176
        btij[11][12] = 1.0
        gtij[11][12] = 0.998793111
        bvij[11][13] = 1.0
        gvij[11][13] = 1.001370076
        btij[11][13] = 1.0
        gtij[11][13] = 1.001150096
        bvij[11][14] = 1.0
        gvij[11][14] = 1.002972346
        btij[11][14] = 1.0
        gtij[11][14] = 1.002229938
        bvij[11][15] = 1.0
        gvij[11][15] = 1.159131722
        btij[11][15] = 1.0
        gtij[11][15] = 3.169143057
        bvij[11][16] = 1.0
        gvij[11][16] = 1.0
        btij[11][16] = 1.0
        gtij[11][16] = 1.0
        bvij[11][17] = 1.0
        gvij[11][17] = 1.190354273
        btij[11][17] = 1.0
        gtij[11][17] = 1.256123503
        bvij[11][18] = 1.0
        gvij[11][18] = 1.0
        btij[11][18] = 1.0
        gtij[11][18] = 1.0
        bvij[11][19] = 0.828967164
        gvij[11][19] = 1.087956749
        btij[11][19] = 0.988937417
        gtij[11][19] = 1.013453092
        bvij[11][20] = 1.0
        gvij[11][20] = 1.0
        btij[11][20] = 1.0
        gtij[11][20] = 1.0
        bvij[11][21] = 1.0
        gvij[11][21] = 1.0
        btij[11][21] = 1.0
        gtij[11][21] = 1.0
        bvij[12][13] = 1.0
        gvij[12][13] = 1.001357085
        btij[12][13] = 1.0
        gtij[12][13] = 1.000235044
        bvij[12][14] = 1.0
        gvij[12][14] = 1.002553544
        btij[12][14] = 1.0
        gtij[12][14] = 1.007186267
        bvij[12][15] = 1.0
        gvij[12][15] = 1.305249405
        btij[12][15] = 1.0
        gtij[12][15] = 2.191555216
        bvij[12][16] = 1.0
        gvij[12][16] = 1.0
        btij[12][16] = 1.0
        gtij[12][16] = 1.0
        bvij[12][17] = 1.0
        gvij[12][17] = 1.219206702
        btij[12][17] = 1.0
        gtij[12][17] = 1.276565536
        bvij[12][18] = 1.0
        gvij[12][18] = 0.599484191
        btij[12][18] = 1.0
        gtij[12][18] = 0.662072469
        bvij[12][19] = 1.0
        gvij[12][19] = 1.0
        btij[12][19] = 1.0
        gtij[12][19] = 1.0
        bvij[12][20] = 1.0
        gvij[12][20] = 1.0
        btij[12][20] = 1.0
        gtij[12][20] = 1.0
        bvij[12][21] = 1.0
        gvij[12][21] = 1.0
        btij[12][21] = 1.0
        gtij[12][21] = 1.0
        bvij[13][14] = 1.0
        gvij[13][14] = 1.00081052
        btij[13][14] = 1.0
        gtij[13][14] = 1.000182392
        bvij[13][15] = 1.0
        gvij[13][15] = 1.342647661
        btij[13][15] = 1.0
        gtij[13][15] = 2.23435404
        bvij[13][16] = 1.0
        gvij[13][16] = 1.0
        btij[13][16] = 1.0
        gtij[13][16] = 1.0
        bvij[13][17] = 1.0
        gvij[13][17] = 1.252151449
        btij[13][17] = 1.0
        gtij[13][17] = 1.294070556
        bvij[13][18] = 1.0
        gvij[13][18] = 1.0
        btij[13][18] = 1.0
        gtij[13][18] = 1.0
        bvij[13][19] = 1.0
        gvij[13][19] = 1.082905109
        btij[13][19] = 1.0
        gtij[13][19] = 1.086557826
        bvij[13][20] = 1.0
        gvij[13][20] = 1.0
        btij[13][20] = 1.0
        gtij[13][20] = 1.0
        bvij[13][21] = 1.0
        gvij[13][21] = 1.0
        btij[13][21] = 1.0
        gtij[13][21] = 1.0
        bvij[14][15] = 1.695358382
        gvij[14][15] = 1.120233729
        btij[14][15] = 1.064818089
        gtij[14][15] = 3.786003724
        bvij[14][16] = 1.0
        gvij[14][16] = 1.0
        btij[14][16] = 1.0
        gtij[14][16] = 1.0
        bvij[14][17] = 1.0
        gvij[14][17] = 0.87018496
        btij[14][17] = 1.049594632
        gtij[14][17] = 1.803567587
        bvij[14][18] = 1.0
        gvij[14][18] = 0.551405318
        btij[14][18] = 0.897162268
        gtij[14][18] = 0.740416402
        bvij[14][19] = 0.975187766
        gvij[14][19] = 1.171714677
        btij[14][19] = 0.973091413
        gtij[14][19] = 1.103693489
        bvij[14][20] = 1.0
        gvij[14][20] = 1.0
        btij[14][20] = 1.0
    }

    private fun setup14() {
        gtij[14][20] = 1.0
        bvij[14][21] = 1.0
        gvij[14][21] = 1.0
        btij[14][21] = 1.0
        gtij[14][21] = 1.0
        bvij[15][16] = 1.0
        gvij[15][16] = 1.0
        btij[15][16] = 1.0
        gtij[15][16] = 1.0
        bvij[15][17] = 1.0
        gvij[15][17] = 1.121416201
        btij[15][17] = 1.0
        gtij[15][17] = 1.377504607
        bvij[15][18] = 1.0
        gvij[15][18] = 1.0
        btij[15][18] = 1.0
        gtij[15][18] = 1.0
        bvij[15][19] = 1.0
        gvij[15][19] = 1.0
        btij[15][19] = 1.0
        gtij[15][19] = 1.0
        bvij[15][20] = 1.0
        gvij[15][20] = 1.0
        btij[15][20] = 1.0
        gtij[15][20] = 1.0
        bvij[15][21] = 1.0
        gvij[15][21] = 1.0
        btij[15][21] = 1.0
        gtij[15][21] = 1.0
        bvij[16][17] = 1.0
        gvij[16][17] = 1.0
        btij[16][17] = 1.0
        gtij[16][17] = 1.0
        bvij[16][18] = 1.0
        gvij[16][18] = 1.143174289
        btij[16][18] = 1.0
        gtij[16][18] = 0.964767932
        bvij[16][19] = 1.0
        gvij[16][19] = 1.0
        btij[16][19] = 1.0
        gtij[16][19] = 1.0
        bvij[16][20] = 1.0
        gvij[16][20] = 1.0
        btij[16][20] = 1.0
        gtij[16][20] = 1.0
        bvij[16][21] = 0.999746847
        gvij[16][21] = 0.993907223
        btij[16][21] = 1.000023103
        gtij[16][21] = 0.990430423
        bvij[17][18] = 1.0
        gvij[17][18] = 1.0
        btij[17][18] = 1.0
        gtij[17][18] = 1.0
        bvij[17][19] = 0.795660392
        gvij[17][19] = 1.101731308
        btij[17][19] = 1.025536736
        gtij[17][19] = 1.022749748
        bvij[17][20] = 1.0
        gvij[17][20] = 1.0
        btij[17][20] = 1.0
        gtij[17][20] = 1.0
        bvij[17][21] = 1.0
        gvij[17][21] = 1.159720623
        btij[17][21] = 1.0
        gtij[17][21] = 0.954215746
        bvij[18][19] = 1.0
        gvij[18][19] = 1.014832832
        btij[18][19] = 1.0
        gtij[18][19] = 0.940587083
        bvij[18][20] = 1.0
        gvij[18][20] = 1.0
        btij[18][20] = 1.0
        gtij[18][20] = 1.0
        bvij[18][21] = 1.0
        gvij[18][21] = 1.038993495
        btij[18][21] = 1.0
        gtij[18][21] = 1.070941866
        bvij[19][20] = 1.0
        gvij[19][20] = 1.0
        btij[19][20] = 1.0
        gtij[19][20] = 1.0
        bvij[19][21] = 1.0
        gvij[19][21] = 1.0
        btij[19][21] = 1.0
        gtij[19][21] = 1.0
        bvij[20][21] = 1.0
        gvij[20][21] = 1.0
        btij[20][21] = 1.0
        gtij[20][21] = 1.0
        for (i in 1..MaxFlds) {
        bvij[i][i] = 1.0
        btij[i][i] = 1.0
        gvij[i][i] = 1 / Dc[i]
        gtij[i][i] = Tc[i]
        for (j in i + 1..MaxFlds) {
        gvij[i][j] = gvij[i][j] * bvij[i][j] * Math.pow(Vc3[i] + Vc3[j], 3.0)
        gtij[i][j] = gtij[i][j] * btij[i][j] * Tc2[i] * Tc2[j]
        bvij[i][j] = Math.pow(bvij[i][j], 2.0)
        btij[i][j] = Math.pow(btij[i][j], 2.0)
        }
        }
        for (i in 1..MaxMdl) {
        for (j in 1..MaxTrmM) {
        gijk[i][j] = -cijk[i][j] * Math.pow(eijk[i][j], 2.0) + bijk[i][j] * gijk[i][j]
        eijk[i][j] = 2 * cijk[i][j] * eijk[i][j] - bijk[i][j]
        cijk[i][j] = -cijk[i][j]
        }
        }
        T0 = 298.15
        d0 = 101.325 / RGERG / T0
        for (i in 1..MaxFlds) {
        n0i[i][3] = n0i[i][3] - 1
        n0i[i][2] = n0i[i][2] + T0
        for (j in 1..7) {
        n0i[i][j] = Rsr * n0i[i][j]
        }
        n0i[i][2] = n0i[i][2] - T0
        n0i[i][1] = n0i[i][1] - ln(d0)
        }
    }

    private fun setupTodo() {
        setup0()
        setup1()
        setup2()
        setup3()
        setup4()
        setup5()
        setup6()
        setup7()
        setup8()
        setup9()
        setup10()
        setup11()
        setup12()
        setup13()
        setup14()
    }
}
