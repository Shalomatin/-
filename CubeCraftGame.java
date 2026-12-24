package com.kubcraft;

import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g3d.*;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.*;
import com.badlogic.gdx.math.*;
import com.badlogic.gdx.utils.*;

public class CubeCraftGame extends ApplicationAdapter {
    private PerspectiveCamera camera;
    private ModelBatch batch;
    private Environment environment;
    private Model[] blockModels;
    private final Array<ModelInstance> world = new Array<>();
    private final int[][][] blocks = new int[GameConfig.WORLD_X][GameConfig.WORLD_Y][GameConfig.WORLD_Z];
    private final Vector3 velocity = new Vector3();
    private final Vector3 tmp = new Vector3();
    private float yaw = -90, pitch = -12;
    private float verticalSpeed = 0;
    private boolean grounded = false;
    private int selected = 1;
    private String message = "WASD: движение | Space: прыжок | ЛКМ: копать | ПКМ: ставить";
    private float messageTime = 8f;
    private boolean androidMode;
    private float previousLookX = -1, previousLookY = -1;
    private boolean touchJumpLatch = false;
    private ModelInstance[][][] instances = new ModelInstance[GameConfig.WORLD_X][GameConfig.WORLD_Y][GameConfig.WORLD_Z];

    @Override public void create() {
        batch = new ModelBatch();
        camera = new PerspectiveCamera(75, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.near = 0.1f; camera.far = 100f;
        camera.position.set(20, 12, 30);
        camera.direction.set(0, 0, -1);
        environment = new Environment();
        environment.set(new ColorAttribute(ColorAttribute.AmbientLight, .72f, .72f, .78f, 1));
        environment.add(new DirectionalLight().set(.85f, .82f, .72f, -1, -2, -1));
        createModels();
        generateWorld();
        androidMode = Gdx.app.getType() == Application.ApplicationType.Android;
        if (!androidMode) Gdx.input.setCursorCatched(true);
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean mouseMoved(int x, int y) {
                if (androidMode || !Gdx.input.isCursorCatched()) return false;
                yaw += Gdx.input.getDeltaX() * .22f;
                pitch = MathUtils.clamp(pitch - Gdx.input.getDeltaY() * .22f, -88, 88);
                updateDirection(); return true;
            }
            @Override public boolean touchDown(int x, int y, int pointer, int button) {
                if (!androidMode && button == Input.Buttons.LEFT) editBlock(false);
                if (!androidMode && button == Input.Buttons.RIGHT) editBlock(true);
                return true;
            }
            @Override public boolean keyDown(int key) {
                if (key == Input.Keys.ESCAPE && !androidMode) Gdx.input.setCursorCatched(!Gdx.input.isCursorCatched());
                if (key >= Input.Keys.NUM_1 && key <= Input.Keys.NUM_4) selected = key - Input.Keys.NUM_0;
                if (key == Input.Keys.SPACE && grounded) { verticalSpeed = 7.2f; grounded = false; }
                return true;
            }
        });
        updateDirection();
    }

    private void createModels() {
        ModelBuilder mb = new ModelBuilder();
        blockModels = new Model[5];
        Color[] colors = { Color.WHITE, new Color(.30f,.68f,.24f,1), new Color(.48f,.29f,.16f,1),
            new Color(.48f,.50f,.53f,1), new Color(.78f,.68f,.40f,1) };
        for (int i=1;i<=4;i++) {
            blockModels[i] = mb.createBox(1,1,1,
                new Material(ColorAttribute.createDiffuse(colors[i])),
                VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal);
        }
    }

    private void generateWorld() {
        for (int x=0;x<GameConfig.WORLD_X;x++) for (int z=0;z<GameConfig.WORLD_Z;z++) {
            int h = 3 + (int)(Math.sin(x*.32)*1.3 + Math.cos(z*.27)*1.1 + Math.sin((x+z)*.17)*.8);
            h = MathUtils.clamp(h, 2, 6);
            for (int y=0;y<=h;y++) {
                int type = y==h ? 1 : (y>=h-2 ? 2 : 3);
                addBlock(x,y,z,type);
            }
            if ((x*13+z*7)%97==0 && h+4<GameConfig.WORLD_Y) {
                for (int y=h+1;y<h+4;y++) addBlock(x,y,z,2);
                for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
                    addBlock(x+dx,h+4,z+dz,1);
            }
        }
        camera.position.set(20, 10, 30);
    }

    private void addBlock(int x,int y,int z,int type) {
        if (!inside(x,y,z) || blocks[x][y][z]!=0) return;
        blocks[x][y][z]=type;
        ModelInstance instance = new ModelInstance(blockModels[type]);
        instance.transform.setToTranslation(x+.5f,y+.5f,z+.5f);
        instances[x][y][z]=instance; world.add(instance);
    }
    private boolean inside(int x,int y,int z) {
        return x>=0&&x<GameConfig.WORLD_X&&y>=0&&y<GameConfig.WORLD_Y&&z>=0&&z<GameConfig.WORLD_Z;
    }
    private void removeBlock(int x,int y,int z) {
        if (!inside(x,y,z)||blocks[x][y][z]==0) return;
        ModelInstance inst=instances[x][y][z]; world.removeValue(inst,true);
        instances[x][y][z]=null; blocks[x][y][z]=0;
    }

    private void updateDirection() {
        float yr=MathUtils.degreesToRadians*yaw, pr=MathUtils.degreesToRadians*pitch;
        camera.direction.set(MathUtils.cos(yr)*MathUtils.cos(pr), MathUtils.sin(pr),
            MathUtils.sin(yr)*MathUtils.cos(pr)).nor();
        camera.up.set(Vector3.Y);
    }

    private void editBlock(boolean place) {
        Vector3 origin = camera.position.cpy();
        Vector3 dir = camera.direction.cpy().nor();
        int lastX=Integer.MIN_VALUE,lastY=0,lastZ=0;
        for(float d=0;d<6;d+=.05f) {
            tmp.set(origin).mulAdd(dir,d);
            int x=MathUtils.floor(tmp.x), y=MathUtils.floor(tmp.y), z=MathUtils.floor(tmp.z);
            if (!inside(x,y,z)) continue;
            if(blocks[x][y][z]!=0) {
                if(place) {
                    if(lastX!=Integer.MIN_VALUE && blocks[lastX][lastY][lastZ]==0) {
                        if(Math.abs(lastX-camera.position.x)>.8f || Math.abs(lastY-camera.position.y)>.8f || Math.abs(lastZ-camera.position.z)>.8f)
                            addBlock(lastX,lastY,lastZ,selected);
                    }
                } else removeBlock(x,y,z);
                return;
            }
            lastX=x;lastY=y;lastZ=z;
        }
    }

    private boolean solidAt(float x,float y,float z) {
        int bx=MathUtils.floor(x), by=MathUtils.floor(y), bz=MathUtils.floor(z);
        return inside(bx,by,bz) && blocks[bx][by][bz]!=0;
    }

    @Override public void render() {
        float dt=Math.min(Gdx.graphics.getDeltaTime(), .04f);
        handleMovement(dt);
        Gdx.gl.glViewport(0,0,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());
        Gdx.gl.glClearColor(.48f,.72f,.94f,1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT|GL20.GL_DEPTH_BUFFER_BIT);
        camera.update();
        batch.begin(camera);
        for(ModelInstance instance:world) batch.render(instance,environment);
        batch.end();
        if(messageTime>0) messageTime-=dt;
        drawHud();
    }

    private void handleMovement(float dt) {
        Vector3 forward=new Vector3(camera.direction.x,0,camera.direction.z).nor();
        Vector3 right=new Vector3(forward).crs(Vector3.Y).nor();
        velocity.setZero();
        if (androidMode) {
            handleTouchControls(forward, right);
        } else {
            if(Gdx.input.isKeyPressed(Input.Keys.W)) velocity.add(forward);
            if(Gdx.input.isKeyPressed(Input.Keys.S)) velocity.sub(forward);
            if(Gdx.input.isKeyPressed(Input.Keys.D)) velocity.add(right);
            if(Gdx.input.isKeyPressed(Input.Keys.A)) velocity.sub(right);
            if(Gdx.input.isKeyPressed(Input.Keys.SPACE) && grounded) { verticalSpeed=7.2f; grounded=false; }
        }
        if(velocity.len2()>0) velocity.nor().scl(5.2f*dt);
        float nx=camera.position.x+velocity.x, nz=camera.position.z+velocity.z;
        if(!solidAt(nx,camera.position.y-1.55f,camera.position.z)) camera.position.x=nx;
        if(!solidAt(camera.position.x,camera.position.y-1.55f,nz)) camera.position.z=nz;
        verticalSpeed-=19f*dt;
        float ny=camera.position.y+verticalSpeed*dt;
        if(verticalSpeed<=0 && solidAt(camera.position.x,ny-1.7f,camera.position.z)) {
            ny=MathUtils.floor(ny-1.7f)+1+1.7f; verticalSpeed=0; grounded=true;
        } else grounded=false;
        if(ny<1.8f) {ny=1.8f;verticalSpeed=0;grounded=true;}
        camera.position.y=ny;
        camera.position.x=MathUtils.clamp(camera.position.x,1,GameConfig.WORLD_X-1);
        camera.position.z=MathUtils.clamp(camera.position.z,1,GameConfig.WORLD_Z-1);
    }

    private void handleTouchControls(Vector3 forward, Vector3 right) {
        int w=Gdx.graphics.getWidth(), h=Gdx.graphics.getHeight();
        boolean jump=false, mine=false, place=false, anyLook=false;
        for(int i=0;i<5;i++) {
            if(!Gdx.input.isTouched(i)) continue;
            float x=Gdx.input.getX(i), y=h-Gdx.input.getY(i);
            if(x < w*.42f && y < h*.62f) {
                float dx=x-w*.19f, dy=y-h*.22f;
                if(dy>28) velocity.add(forward);
                if(dy < -28) velocity.sub(forward);
                if(dx>28) velocity.add(right);
                if(dx < -28) velocity.sub(right);
            } else if (x > w*.48f && y < h*.72f) {
                anyLook=true;
                if(previousLookX >= 0) {
                    yaw += (x-previousLookX)*.22f;
                    pitch = MathUtils.clamp(pitch-(y-previousLookY)*.22f,-88,88);
                    updateDirection();
                }
                previousLookX=x; previousLookY=y;
            }
            if(x>w*.78f && y>h*.72f) jump=true;
            if(x>w*.82f && y<h*.27f) mine=true;
            if(x>w*.64f && x<w*.82f && y<h*.27f) place=true;
        }
        if(!anyLook) { previousLookX=-1; previousLookY=-1; }
        if(jump && !touchJumpLatch && grounded) { verticalSpeed=7.2f; grounded=false; }
        touchJumpLatch=jump;
        if(mine) editBlock(false);
        if(place) editBlock(true);
    }

    private void drawHud() {
        // Простая HUD-надпись через встроенный BitmapFont.
        if(font==null) { font=new BitmapFont(); font.setColor(Color.WHITE); }
        hud.setProjectionMatrix(hud.getProjectionMatrix());
        hud.begin();
        font.draw(hud,"КУБКРАФТ  |  Блок: "+new String[]{"","Трава","Земля","Камень","Песок"}[selected],12,Gdx.graphics.getHeight()-14);
        if(androidMode) {
            font.draw(hud,"ЛЕВО: движение   ПРАВО: обзор",12,Gdx.graphics.getHeight()-36);
            font.draw(hud,"Прыжок — справа сверху | Поставить / Сломать — справа снизу",12,Gdx.graphics.getHeight()-58);
            font.draw(hud,"Прыжок",Gdx.graphics.getWidth()-115,Gdx.graphics.getHeight()*.88f);
            font.draw(hud,"Поставить",Gdx.graphics.getWidth()-235,Gdx.graphics.getHeight()*.16f);
            font.draw(hud,"Сломать",Gdx.graphics.getWidth()-105,Gdx.graphics.getHeight()*.16f);
        } else {
            font.draw(hud,"WASD — ходить | Мышь — обзор | Space — прыжок",12, Gdx.graphics.getHeight()-36);
            font.draw(hud,"ЛКМ — сломать | ПКМ — поставить | 1-4 — блок | ESC — курсор",12,Gdx.graphics.getHeight()-58);
        }
        font.draw(hud,"Прицел: +",Gdx.graphics.getWidth()/2f-4,Gdx.graphics.getHeight()/2f+5);
        hud.end();
    }
    private SpriteBatch hud;
    private BitmapFont font;

    @Override public void resize(int width,int height) {
        camera.viewportWidth=width; camera.viewportHeight=height; camera.update();
        if(hud==null) hud=new SpriteBatch();
    }
    @Override public void dispose() {
        batch.dispose(); if(hud!=null)hud.dispose(); if(font!=null)font.dispose();
        for(Model m:blockModels) if(m!=null)m.dispose();
    }
}
