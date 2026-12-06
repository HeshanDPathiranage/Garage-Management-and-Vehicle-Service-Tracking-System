import { Float, Sparkles } from '@react-three/drei'
import { Canvas, useFrame } from '@react-three/fiber'
import { useEffect, useMemo, useRef, useState } from 'react'
import type { Group } from 'three'
import luxuryWheelFallback from '../assets/luxury-wheel-hero.jpg'

function WheelAssembly() {
  const wheelRef = useRef<Group>(null)
  const spokes = useMemo(() => Array.from({ length: 10 }, (_, index) => (index / 10) * Math.PI * 2), [])
  const lugs = useMemo(() => Array.from({ length: 5 }, (_, index) => (index / 5) * Math.PI * 2), [])

  useFrame((state, delta) => {
    if (!wheelRef.current) return
    wheelRef.current.rotation.z -= delta * 0.28
    const targetY = 0.42 + state.pointer.x * 0.18
    const targetX = -0.14 - state.pointer.y * 0.12
    wheelRef.current.rotation.y += (targetY - wheelRef.current.rotation.y) * 0.05
    wheelRef.current.rotation.x += (targetX - wheelRef.current.rotation.x) * 0.05
  })

  return (
    <Float speed={1.5} rotationIntensity={0.18} floatIntensity={0.35}>
      <group ref={wheelRef} rotation={[-0.14, 0.42, 0]} scale={1.12}>
        {/* Performance tire */}
        <mesh>
          <torusGeometry args={[1.52, 0.38, 28, 72]} />
          <meshStandardMaterial color="#121214" roughness={0.86} metalness={0.08} />
        </mesh>

        {/* Tire shoulder ring */}
        <mesh rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[1.28, 1.28, 0.72, 64, 1, true]} />
          <meshStandardMaterial color="#18181b" roughness={0.6} metalness={0.25} />
        </mesh>

        {/* Forged rim barrel */}
        <mesh rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[1.21, 1.21, 0.68, 64, 1, true]} />
          <meshStandardMaterial color="#27282c" roughness={0.24} metalness={0.88} />
        </mesh>

        {/* Outer lip */}
        <mesh position={[0, 0, 0.32]}>
          <torusGeometry args={[1.21, 0.045, 16, 72]} />
          <meshStandardMaterial color="#b9bcc2" roughness={0.16} metalness={0.95} />
        </mesh>

        {/* Signature gold rim pinstripe */}
        <mesh position={[0, 0, 0.345]}>
          <torusGeometry args={[1.15, 0.016, 12, 72]} />
          <meshStandardMaterial color="#d4af37" roughness={0.2} metalness={0.92} emissive="#4d3a08" emissiveIntensity={0.35} />
        </mesh>

        {/* Carbon-ceramic brake disc */}
        <mesh position={[0, 0, -0.08]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.92, 0.92, 0.07, 48]} />
          <meshStandardMaterial color="#2f3136" roughness={0.45} metalness={0.72} />
        </mesh>

        {/* Brushed gold 6-piston brake caliper */}
        <mesh position={[0.68, 0.42, -0.02]} rotation={[0, 0, 0.56]}>
          <boxGeometry args={[0.36, 0.58, 0.24]} />
          <meshStandardMaterial color="#d4af37" roughness={0.24} metalness={0.86} />
        </mesh>

        {/* Forged multi-spoke star */}
        {spokes.map((angle) => (
          <group key={angle} rotation={[0, 0, angle]}>
            <mesh position={[0, 0.66, 0.16]} rotation={[0.14, 0, 0]}>
              <boxGeometry args={[0.085, 0.96, 0.08]} />
              <meshStandardMaterial color="#9ea3ac" roughness={0.22} metalness={0.9} />
            </mesh>
            <mesh position={[0.05, 0.66, 0.15]} rotation={[0.14, 0, -0.08]}>
              <boxGeometry args={[0.04, 0.94, 0.065]} />
              <meshStandardMaterial color="#25272b" roughness={0.3} metalness={0.85} />
            </mesh>
          </group>
        ))}

        {/* Center hub & gold center-lock cap */}
        <mesh position={[0, 0, 0.18]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.32, 0.36, 0.2, 36]} />
          <meshStandardMaterial color="#1f2024" roughness={0.26} metalness={0.88} />
        </mesh>
        <mesh position={[0, 0, 0.29]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.15, 0.18, 0.08, 32]} />
          <meshStandardMaterial color="#d4af37" roughness={0.18} metalness={0.95} />
        </mesh>

        {/* Titanium lug bolts */}
        {lugs.map((angle) => (
          <mesh
            key={angle}
            position={[Math.cos(angle) * 0.24, Math.sin(angle) * 0.24, 0.28]}
            rotation={[Math.PI / 2, 0, 0]}
          >
            <cylinderGeometry args={[0.026, 0.026, 0.05, 16]} />
            <meshStandardMaterial color="#d4af37" roughness={0.2} metalness={0.95} />
          </mesh>
        ))}
      </group>
    </Float>
  )
}

function canUseWebGL(): boolean {
  if (typeof window === 'undefined') return false
  try {
    const canvas = document.createElement('canvas')
    return Boolean(window.WebGLRenderingContext && (canvas.getContext('webgl2') || canvas.getContext('webgl')))
  } catch {
    return false
  }
}

export default function HeroWheel3D() {
  const [useStaticFallback, setUseStaticFallback] = useState(() => {
    if (typeof window === 'undefined') return true
    return window.matchMedia('(max-width: 768px)').matches || !canUseWebGL()
  })

  useEffect(() => {
    const media = window.matchMedia('(max-width: 768px)')
    const sync = () => setUseStaticFallback(media.matches || !canUseWebGL())
    sync()
    media.addEventListener('change', sync)
    return () => media.removeEventListener('change', sync)
  }, [])

  if (useStaticFallback) {
    return (
      <div className="hero-3d-fallback">
        <img src={luxuryWheelFallback} alt="Precision forged performance wheel and gold brake caliper" />
      </div>
    )
  }

  return (
    <div className="hero-3d-canvas" aria-hidden="true">
      <Canvas
        dpr={[1, 1.5]}
        camera={{ position: [0, 0.15, 4.9], fov: 40 }}
        gl={{ antialias: true, alpha: true, powerPreference: 'high-performance' }}
      >
        <ambientLight intensity={0.55} />
        <directionalLight position={[4, 5, 5]} intensity={2.4} color="#fff5df" />
        <pointLight position={[-4, -2, 3]} intensity={1.8} color="#d4af37" />
        <spotLight position={[0, 5, 2]} angle={0.45} penumbra={0.9} intensity={2.6} color="#f5d57a" />
        <WheelAssembly />
        <Sparkles count={28} scale={[5.5, 4.5, 3]} size={1.6} speed={0.28} opacity={0.45} color="#d4af37" />
      </Canvas>
    </div>
  )
}
