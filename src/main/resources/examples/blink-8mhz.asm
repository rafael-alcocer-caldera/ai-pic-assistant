;********************************************************
; PIC16F818 - 8 MHz Internal Oscillator & RB0 LED Blink
; Example source file for testing /api/pic/upload-asm
;********************************************************
    LIST P=16F818
    #include <p16f818.inc>

    __CONFIG _INTRC_IO & _WDT_OFF & _PWRTE_ON & _MCLR_ON & _BODEN_ON & _LVP_OFF & _CPD_OFF & _CP_OFF

D1      EQU 0x20
D2      EQU 0x21

    ORG 0x0000
    GOTO START

START
    BANKSEL OSCCON
    MOVLW   0x70            ; IRCF<2:0> = 111 -> 8 MHz internal clock
    MOVWF   OSCCON

    BANKSEL TRISB
    BCF     TRISB, 0        ; Configure RB0 as output

    BANKSEL PORTB
    CLRF    PORTB

MAIN_LOOP
    BSF     PORTB, 0        ; LED ON
    CALL    DELAY
    BCF     PORTB, 0        ; LED OFF
    CALL    DELAY
    GOTO    MAIN_LOOP

DELAY
    MOVLW   0xFF
    MOVWF   D1
OUTER
    MOVLW   0xFF
    MOVWF   D2
INNER
    DECFSZ  D2, F
    GOTO    INNER
    DECFSZ  D1, F
    GOTO    OUTER
    RETURN

    END
